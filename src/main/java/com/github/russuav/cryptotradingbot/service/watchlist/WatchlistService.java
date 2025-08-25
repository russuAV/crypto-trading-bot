package com.github.russuav.cryptotradingbot.service.watchlist;

import com.github.russuav.cryptotradingbot.service.MarketService;
import lombok.Data;
import org.springframework.stereotype.Service;
import com.github.russuav.cryptotradingbot.model.Candle;
import com.github.russuav.cryptotradingbot.telegram.TelegramNotifier;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Data
@Service
public class WatchlistService {
    private final Map<String, Set<Double>> trackedLevels;
    private final WatchlistStorageService watchlistStorageService;
    private final MarketService marketService;
    private final TelegramNotifier notifier;

    public WatchlistService(WatchlistStorageService watchlistStorageService,
                            MarketService marketService, TelegramNotifier notifier) {
        this.watchlistStorageService = watchlistStorageService;
        this.trackedLevels = watchlistStorageService.loadWatchlistFromFile();
        this.marketService = marketService;
        this.notifier = notifier;
    }

    public void addLevel(String symbol, double level) {
        trackedLevels.computeIfAbsent(symbol, k -> new HashSet<>()).add(level);
        watchlistStorageService.saveWatchlistToFile(trackedLevels);
    }

    public boolean removeLevel(String symbol, double level) {
        Set<Double> levels = trackedLevels.get(symbol);
        if (levels != null) {
            levels.remove(level);
            if (levels.isEmpty()) trackedLevels.remove(symbol);
            watchlistStorageService.saveWatchlistToFile(trackedLevels);
            return true;
        }
        return false;
    }

    public boolean removeSymbol(String symbol) {
        trackedLevels.remove(symbol);
        watchlistStorageService.saveWatchlistToFile(trackedLevels);
        return true;
    }

    public String getFormattedWatchlist() {
        if (trackedLevels.isEmpty()) {
            return "📭 Сейчас ничего не отслеживается";
        }

        StringBuilder sb = new StringBuilder("📋 Список отслеживания:\n");
        trackedLevels.forEach((symbol, levels) -> {
            for (double level : levels) {
                sb.append("• ").append(symbol).append(" → ").append(level).append("\n");
            }
        });
        return sb.toString();
    }

    public String getFormattedTopTickersList(int limit) {
        StringBuilder sb = new StringBuilder("Top-tickers list:\n");
        marketService.getTopSymbols(limit).forEach(s -> {
            sb.append("• ").append(s).append("\n");
        });
        return sb.toString();
    }

    public void sendTopTickersSafely(int limit) {
        String fullText = getFormattedTopTickersList(limit);

        int maxLength = 4000;
        for (int i = 0; i < fullText.length(); i += maxLength) {
            String chunk = fullText.substring(i, Math.min(i + maxLength, fullText.length()));
            notifier.sendMessage(chunk);
        }
    }

    public void resetWatchlist() {
        trackedLevels.clear();
        watchlistStorageService.saveWatchlistToFile(trackedLevels);
    }

    public void checkTrackedLevels() {
        trackedLevels.forEach((symbol, levels) -> {
            try {
                List<Candle> candles = marketService.getRecentCandles(symbol, "1", 48);
                if (candles.isEmpty()) return;

                double lastPrice = candles.getFirst().getClose();
                Set<Double> toRemove = new HashSet<>();

                for (double level : levels) {
                    double tolerance = level * 0.005;

                    if (Math.abs(lastPrice - level) <= tolerance) {
                        notifier.sendMessage(String.format("📡 %s рядом с уровнем %.4f (текущая: %.4f)",
                                symbol, level, lastPrice
                        ));
                    }
                    if (Math.abs(lastPrice - level) <= tolerance) {
                        notifier.sendMessage(String.format("🎯 %s достиг уровня %.4f — удаляю из отслеживания",
                                symbol, level));
                        toRemove.add(level);
                    }
                }

                levels.removeAll(toRemove);
                if (levels.isEmpty()) {
                    trackedLevels.remove(symbol);
                }
            } catch (Exception e) {
                notifier.sendMessage("❌ Ошибка при проверке " + symbol + ": " + e.getMessage());
                e.printStackTrace();
            }
        });
    }
}