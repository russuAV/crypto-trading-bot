package com.github.russuav.cryptotradingbot.strategy;

import com.google.common.util.concurrent.RateLimiter;
import com.github.russuav.cryptotradingbot.api.monitoring.PositionMonitorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.ta4j.core.BarSeries;
import org.ta4j.core.indicators.EMAIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import com.github.russuav.cryptotradingbot.api.trade.BybitOrderService;
import com.github.russuav.cryptotradingbot.api.info.BybitPositionInfoService;
import com.github.russuav.cryptotradingbot.util.RequestCounter;
import com.github.russuav.cryptotradingbot.config.BotStrategyConfig;
import com.github.russuav.cryptotradingbot.config.EnvConfig;
import com.github.russuav.cryptotradingbot.model.Candle;
import com.github.russuav.cryptotradingbot.model.Position;
import com.github.russuav.cryptotradingbot.model.SymbolTradingLimits;
import com.github.russuav.cryptotradingbot.telegram.TelegramNotifier;
import com.github.russuav.cryptotradingbot.api.info.BybitLimitsService;
import com.github.russuav.cryptotradingbot.service.MarketService;
import com.github.russuav.cryptotradingbot.util.TechnicalAnalyzer;
import com.github.russuav.cryptotradingbot.util.TradeUtils;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

@Slf4j
@RequiredArgsConstructor
@Component
public class EmaBtcAdxVolOsc {
    private final TechnicalAnalyzer technicalAnalyzer;
    private final BybitOrderService bybitOrderService;
    private final BybitPositionInfoService bybitPositionInfoService;
    private final PositionMonitorService positionMonitorService;
    private final MarketService marketService;
    private final TelegramNotifier notifier;
    private final BybitLimitsService limitsService;

    private final ExecutorService threadPool =
            Executors.newFixedThreadPool(BotStrategyConfig.THREAD_POOL_SIZE);
    private final RateLimiter candleLimiter =
            RateLimiter.create(BotStrategyConfig.CANDLE_RATE_LIMIT); // для свечей
    private final RateLimiter orderLimiter =
            RateLimiter.create(BotStrategyConfig.ORDER_RATE_LIMIT); // для сделок

    public void runWithPreciseStart() {
        new Thread(() -> {
            while (true) {
                try {
                    // для полноценного анализа ждем закрытия свечи
                    ZonedDateTime now = ZonedDateTime.now(ZoneId.of("UTC"));
                    int minute = now.getMinute();
                    int nextQuarter = ((minute / 15) + 1) * 15;

                    if (nextQuarter >= 60) {
                        now = now.plusHours(1);
                        nextQuarter = 0;
                    }

                    ZonedDateTime next = now.withMinute(nextQuarter).withSecond(2).withNano(0);
                    Duration waitDuration = Duration.between(ZonedDateTime.now(ZoneId.of("UTC")), next);
                    long waitMillis = waitDuration.toMillis();

                    log.info("⏳ Ждём до следующей свечи: {} (через {} минут)",
                            next, waitMillis / 1000 / 60);
                    Thread.sleep(waitMillis);

                    long start = System.currentTimeMillis();
                    log.info("🔍 ⏱ Запуск анализа после закрытия свечи: {}", next);

                    analyzeAllSymbols(marketService, notifier, limitsService);

                    long end = System.currentTimeMillis();
                    double durationSeconds = (end - start) / 1000.0;
                    log.info("✅ Завершён анализ за {} с", durationSeconds);
                    log.info("🔢 Кол-во запросов к Bybit за цикл: {}", RequestCounter.get());
                    RequestCounter.reset();
                } catch (Exception e) {
                    log.error("❌ Ошибка в планировщике: {}", e.getMessage(), e);
                }
            }
        }).start();
    }

    public void analyzeAllSymbols(MarketService marketService, TelegramNotifier notifier,
                                  BybitLimitsService limitsService) {
        try {
            // Получаем список торговых пар (symbols), например: BTCUSDT, ETHUSDT
            // список фильтруется по суточному обороту символа >500k $
            Set<String> topSymbols = new HashSet<>(marketService.getTopSymbols(600));

            // Соединяем список выше с символами, по которым уже открыты позиции,
            // если вдруг символ не попал при текущем анализе в >500k
            List<Position> allPositions = bybitPositionInfoService.getAllPositions();
            Map<String, Position> positionMap = allPositions.stream()
                    .filter(Position::isOpen)
                    .collect(Collectors.toMap(Position::getSymbol, p -> p));
            topSymbols.addAll(positionMap.keySet());

            // проверяем не во флэте ли биткоин
            boolean btcTrend = technicalAnalyzer.isBTCtrending(marketService);

            // запускаем анализ символов в многопоточном режиме
            List<Future<?>> futures = new ArrayList<>();
            for (String symbol : topSymbols) {
                futures.add(threadPool.submit(() -> analyzeSymbol(
                        symbol, marketService, notifier, limitsService, positionMap, btcTrend)));
            }

            for (Future<?> f : futures) {
                try {
                    f.get(20, TimeUnit.SECONDS);
                } catch (TimeoutException e) {
                    log.warn("⏳ Время ожидания истекло для одного из тикеров");
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    log.warn("Поток был прерван. Завершаю выполнение.");
                    return;
                }
            }
        } catch (Exception e) {
            log.error("Ошибка в анализе всех символов: {}", e.getMessage(), e);
        }
    }


    public void analyzeSymbol(String symbol, MarketService marketService, TelegramNotifier notifier,
                              BybitLimitsService limitsService, Map<String, Position> positionMap,
                              boolean btcTrend) {
        try {
            candleLimiter.acquire();
            // запрашиваем свечи по символу
            List<Candle> candles = marketService.getRecentCandles(
                    symbol, BotStrategyConfig.timeframes, BotStrategyConfig.CANDLE_LIMIT);

            if (candles.size() < BotStrategyConfig.EMA_SLOW + 2) return;
            candles.sort(Comparator.comparingLong(Candle::getTimestamp));

            // Убираем последнюю свечу, т.к она только открылась и мешает правильному анализу.
            // Анализ рынка проводим по закрытым свечам
            List<Candle> closed15 = candles.subList(0, candles.size() - 1);

            // Строим серию свечей, для определения тренда
            BarSeries series = technicalAnalyzer.createBarSeries(symbol, closed15);
            ClosePriceIndicator close = new ClosePriceIndicator(series);
            EMAIndicator fast = new EMAIndicator(close, BotStrategyConfig.EMA_FAST);
            EMAIndicator slow = new EMAIndicator(close, BotStrategyConfig.EMA_SLOW);

            int last = series.getEndIndex();
            double fastPrev = fast.getValue(last - 1).doubleValue();
            double slowPrev = slow.getValue(last - 1).doubleValue();
            double fastLast = fast.getValue(last).doubleValue();
            double slowLast = slow.getValue(last).doubleValue();

            // Определяем лимиты для символа (макс. допустимое количество, шаг позиции)
            SymbolTradingLimits limits = limitsService.getLimitsWithRetries(symbol, 3);
            if (limits == null) {
                log.warn("⚠ Пропуск {} — лимиты не получены даже после повторов", symbol);
                return;
            }
            double step = limits.getQtyStep();
            String qtyStr;

            // проверяем открыта ли позиция по анализируемому символу
            if (positionMap.containsKey(symbol)) {
                Position position = positionMap.get(symbol);
                double size = position.size;

                boolean isLong = position.getSide().equals("Buy");
                boolean isTrendReversed = (isLong && fastLast < slowLast)
                        || (!isLong && fastLast > slowLast); // true если тренд сменился

                qtyStr = TradeUtils.formatQty(size, step);

                // если тренд сменился закрываем позицию
                if (isTrendReversed) {
                    String side = isLong ? "Sell" : "Buy";

                    orderLimiter.acquire();
                    boolean closed = bybitOrderService.cancelOrder(symbol, side, qtyStr);
                    if (closed) {
                        log.info("🔄 Закрыта позиция {} по смене тренда {}",
                                symbol, BotStrategyConfig.TS_FMT.format(LocalDateTime.now()));
                        positionMonitorService.removePosition(symbol);
                    } else  {
                        log.warn("⚠ Не удалось закрыть позицию {}", symbol);
                    }
                } else return;
            }

            // если биткоин во флэте - не торгуем
//            if (!btcTrend) return;

            Candle lastCandle = candles.getLast();
            double entryPrice = lastCandle.getOpen();
            double atr = TechnicalAnalyzer.calculateATR(closed15, BotStrategyConfig.ATR_PERIOD);
            double atrRatio = atr / lastCandle.getClose();

            // Atr - показывает волатильность рынка. Если волатильность маленькая или большая - не торгуем
//            if (atrRatio < BotStrategyConfig.MIN_ATR_RATIO || atrRatio > BotStrategyConfig.MAX_ATR_RATIO) {
////                log.debug("Пропуск {}: ATR {} вне диапазона {}-{}",
////                        symbol, atrRatio * 100, MIN_ATR_RATIO * 100, MAX_ATR_RATIO * 100);
//                return;
//            }

            // Adx - индекс силы тренда. Если меньше указанного значения - не торгуем
            double adx = TechnicalAnalyzer.calculateADX(closed15, BotStrategyConfig.ADX_PERIOD);
            if (adx < BotStrategyConfig.ADX_THRESHOLD) {
                return;
            }

            // проверяем на резкий памп/дамп - если есть таковые - не торгуем
            boolean isVolumeSpike = TechnicalAnalyzer.isVolumeSpike(closed15);

            // определяем сумму на позицию
            assert EnvConfig.TRADE_AMOUNT != null;
            double qty = TradeUtils.calculateQty(Double.parseDouble(EnvConfig.TRADE_AMOUNT),
                    entryPrice, step, limits.maxQty);

            if (qty <= 0) return;

            // проверяем подтверждается ли объемом тренд
            List<Double> volumeSeries = closed15.stream()
                    .map(Candle::getVolume)
                    .toList();
            double volOsc = technicalAnalyzer.calculateVolumeOscillator(volumeSeries,
                    BotStrategyConfig.SHORT_VOL_PERIOD, BotStrategyConfig.LONG_VOL_PERIOD);
            boolean volOscIsSignal = volOsc > BotStrategyConfig.VOL_OSC_THRESHOLD;

            // определяем количество открываемой позиции
            qtyStr = TradeUtils.formatQty(qty, step);

            // при всех соблюденных условиях открываем позицию
            // если тренд вверх - открываем лонг, иначе шорт
            boolean isLong = fastLast > slowLast;
            String side = isLong ? "Buy" : "Sell";

            if (volOscIsSignal) {
                orderLimiter.acquire();
                if (bybitOrderService.placeMarketOrder(symbol, side, qtyStr, atr, entryPrice)) {
                    log.info("Открыт {} {}, time={} atr={}, volOsc={}",
                            side.toUpperCase(), symbol,
                            BotStrategyConfig.TS_FMT.format(Instant.ofEpochMilli(lastCandle.getTimestamp())),
                            atrRatio, volOsc);
                    positionMonitorService.addOpenPosition(symbol, entryPrice, atr, isLong);
                }
            }
        } catch (Exception ex) {
            log.warn("Ошибка в анализе символа {}: {}", symbol, ex.getMessage());
        }
    }
}