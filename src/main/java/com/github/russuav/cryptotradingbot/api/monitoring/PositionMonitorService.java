package com.github.russuav.cryptotradingbot.api.monitoring;

import com.github.russuav.cryptotradingbot.api.info.BybitPositionInfoService;
import com.github.russuav.cryptotradingbot.api.trade.BybitPositionService;
import com.github.russuav.cryptotradingbot.model.Candle;
import com.github.russuav.cryptotradingbot.model.Position;
import com.github.russuav.cryptotradingbot.service.MarketService;
import com.github.russuav.cryptotradingbot.telegram.TelegramNotifier;
import com.github.russuav.cryptotradingbot.util.TechnicalAnalyzer;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PositionMonitorService {

    private final BybitPositionInfoService bybitPositionInfoService;
    private final BybitPositionService bybitPositionService;
    private final MarketService marketService;
    private final TelegramNotifier notifier;

    // локальное хранилище открытых позиций
    private final Map<String, OpenPositionTracker> openPositions = new ConcurrentHashMap<>();

    public void addOpenPosition(String symbol, double entryPrice, double atr, boolean isLong) {
        openPositions.put(symbol, new OpenPositionTracker(symbol, entryPrice, atr, isLong));
    }

    public void removePosition(String symbol) {
        openPositions.remove(symbol);
    }

    public void monitorOpenPositions() {
        try {
            // 1) Получаем актуальные позиции с биржи
            List<Position> allPositions = bybitPositionInfoService.getAllPositions();
            Map<String, Position> positionMap = allPositions.stream()
                    .filter(Position::isOpen)
                    .collect(Collectors.toMap(Position::getSymbol, p -> p));

            // 2) Удаляем локальные трекеры для закрытых позиций
            Set<String> closedSymbols = new HashSet<>(openPositions.keySet());
            closedSymbols.removeAll(positionMap.keySet());
            closedSymbols.forEach(symbol -> {
                openPositions.remove(symbol);
                log.info("🧹 Позиция {} закрыта на бирже — удаляем локальный трекер", symbol);
            });

            Map<String, Double> lastPrices = marketService.getAllLastPrices();

            for (Map.Entry<String, OpenPositionTracker> entry : openPositions.entrySet()) {
                String symbol = entry.getKey();
                OpenPositionTracker tracker = entry.getValue();
                Position position = positionMap.get(symbol);

                if (position == null || position.getSize() == 0) continue;

                Double currentPrice = lastPrices.get(symbol);
                if (currentPrice == null || currentPrice <= 0) continue;

                tracker.updateHighLow(currentPrice);

                handleBreakeven(symbol, tracker, position, currentPrice);
                handleTrailing(symbol, tracker, currentPrice);
                handleTrailingAdjustment(symbol, tracker);
            }


        } catch (Exception e) {
            log.error("Ошибка мониторинга позиций", e);
        }
    }

    // 1) Перевод в безубыток
    private void handleBreakeven(String symbol, OpenPositionTracker tracker,
                                 Position position, double currentPrice) throws Exception {
        if (tracker.isMovedToBreakeven()) return;

        double entryPrice = tracker.getEntryPrice();
        boolean isLong = tracker.isLong();
        double profitTarget = isLong ? entryPrice * 1.04 : entryPrice * 0.96;
        double breakevenBuffer = entryPrice * 0.0015;  // 0.15%

        boolean shouldMove = isLong ? currentPrice >= profitTarget : currentPrice <= profitTarget;
        if (!shouldMove) return;

        double breakevenPrice = isLong
                ? entryPrice + breakevenBuffer
                : entryPrice - breakevenBuffer;

        double currentStop = position.getStopLoss();
        boolean betterStop = isLong ? currentStop < breakevenPrice : currentStop > breakevenPrice;

        if (betterStop) {
            bybitPositionService.setStopLoss(symbol, breakevenPrice, isLong);
            tracker.setMovedToBreakeven(true);
            notifier.sendMessage(String.format(
                    "🔒 %s: стоп переведён в безубыток %.2f → %.5f (цена: %.5f)",
                    symbol, entryPrice, breakevenPrice, currentPrice
            ));
        }
    }

    // 2) Активация трейлинга при достижении 2xATR прибыли
    private void handleTrailing(String symbol, OpenPositionTracker tracker, double currentPrice) throws Exception {
        if (!tracker.isTrailingActivated()) {
            double profitThreshold = tracker.isLong()
                    ? tracker.getEntryPrice() + tracker.getAtr() * 2
                    : tracker.getEntryPrice() - tracker.getAtr() * 2;

            boolean shouldActivate = tracker.isLong()
                    ? currentPrice >= profitThreshold
                    : currentPrice <= profitThreshold;

            if (shouldActivate) {
                double trailingDistance = tracker.getAtr() * 2.2;
                double activationPrice = tracker.isLong()
                        ? currentPrice * 0.997
                        : currentPrice * 1.003;

                boolean success = bybitPositionService.setTrailingStop(
                        symbol, trailingDistance, activationPrice, marketService, notifier);
                if (success) {
                    tracker.setTrailingActivated(true);
                    tracker.setTrailingDistance(trailingDistance);
                    tracker.setActivationPrice(activationPrice);
                    log.info("🔄 Трейлинг активирован для {}: расстояние {}, активация {}",
                            symbol, trailingDistance, activationPrice);
                }
            }
        }
    }

    // 3) Динамическое обновление трейлинга при изменении волатильности
    private void handleTrailingAdjustment(String symbol, OpenPositionTracker tracker) throws Exception {
        if (!tracker.trailingActivated) return;

        List<Candle> recentCandles = marketService.getRecentCandles(symbol, "15", 20);
        if (recentCandles.size() < 15) return;

        recentCandles.sort(Comparator.comparingLong(Candle::getTimestamp));
        List<Candle> closed15 = recentCandles.subList(0, recentCandles.size() - 1);

        double newAtr = TechnicalAnalyzer.calculateATR(closed15, 14);
        double newTrailingDistance = newAtr * 1.5;

        double delta = Math.abs(newTrailingDistance - tracker.trailingDistance);
        if (delta <= tracker.trailingDistance * 0.1) return; // изменения <10% — не обновляем

        boolean success = bybitPositionService.setTrailingStop(
                symbol, newTrailingDistance, tracker.activationPrice, marketService, notifier
        );

        if (success) {
            tracker.trailingDistance = newTrailingDistance;
            log.info("♻️ Трейлинг обновлён для {}: новое расстояние = {}", symbol, newTrailingDistance);
        }
    }

    @Data
    public static class OpenPositionTracker {
        private final String symbol;
        private final double entryPrice;
        private final double atr;
        private final boolean isLong;

        private boolean movedToBreakeven = false;
        private boolean trailingActivated = false;
        private double trailingDistance = 0.0;
        private double activationPrice = 0.0;
        private double highestPrice; // для лонгов
        private double lowestPrice;  // для шортов

        public OpenPositionTracker(String symbol, double entryPrice, double atr, boolean isLong) {
            this.symbol = symbol;
            this.entryPrice = entryPrice;
            this.atr = atr;
            this.isLong = isLong;
            this.highestPrice = entryPrice;
            this.lowestPrice = entryPrice;
        }

        public void updateHighLow(double currentPrice) {
            if (isLong) {
                highestPrice = Math.max(highestPrice, currentPrice);
            } else {
                lowestPrice = Math.min(lowestPrice, currentPrice);
            }
        }
    }
}