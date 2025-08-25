package com.github.russuav.cryptotradingbot.telegram;

import com.github.russuav.cryptotradingbot.service.MarketService;
import com.github.russuav.cryptotradingbot.service.watchlist.WatchlistService;
import lombok.AllArgsConstructor;
import lombok.Data;
import org.springframework.stereotype.Component;

import java.util.List;

@Data
@AllArgsConstructor
@Component
public class TelegramCommandHandler {
    private final TelegramNotifier notifier;
    private final MarketService marketService;
    private final WatchlistService watchlistService;

    public void handle(String message) {
        try {
            String[] parts = message.trim().split("\\s+");

            if (parts[0].equalsIgnoreCase("/track")) {
                // 📌 Вариант: /track SYMBOL PRICE
                if (parts.length == 3) {
                    String symbol = parts[1].toUpperCase();
                    double level = Double.parseDouble(parts[2]);

                    List<String> checkTicker = marketService.findMatchingTickers(symbol);
                    if (!checkTicker.contains(symbol)) {
                        notifier.sendMessage("❌ Не найден тикер " + symbol + ". Возможно ты имел ввиду " +
                                checkTicker.getFirst() + " ?");
                        return;
                    }

                    watchlistService.addLevel(symbol, level);
                    notifier.sendMessage("🔔 Отслеживаю " + symbol + " на уровне " + level);
                    System.out.println("✅ Добавлено отслеживание: " + symbol + " @ " + level);
                    return;
                }

                // 🔍 Вариант: /track PREFIX — показать возможные тикеры
                if (parts.length == 2) {
                    String prefix = parts[1].toUpperCase();
                    List<String> matches = marketService.findMatchingTickers(prefix);

                    if (matches.isEmpty()) {
                        notifier.sendMessage("❌ Не нашёл тикеров, начинающихся с " + prefix);
                    } else {
                        StringBuilder sb = new StringBuilder("🔍 Похожие тикеры:\n");
                        for (String match : matches) {
                            sb.append("• ").append(match).append("\n");
                        }
                        sb.append("\nЧтобы отслеживать, введи:\n/track TICKER УРОВЕНЬ");
                        notifier.sendMessage(sb.toString());
                    }
                    return;
                }

                notifier.sendMessage("📎 Пример команды:\n/track NOTUSDT 0.185");
                return;
            }
            if (parts[0].equalsIgnoreCase("/untrack")) {
                if (parts.length == 3) {
                    String symbol = parts[1].toUpperCase();
                    double level = Double.parseDouble(parts[2]);

                    if (watchlistService.removeLevel(symbol, level)) {
                        notifier.sendMessage("🧹 Удалён уровень " + level + " для " + symbol);
                    } else {
                        notifier.sendMessage("⚠️ Уровень не найден");
                    }
                    return;
                }
                if (parts.length == 2) {
                    String symbol = parts[1].toUpperCase();

                    if (watchlistService.removeSymbol(symbol)) {
                        notifier.sendMessage("🧹 Удалил " + symbol + " из отслеживания");
                    } else {
                        notifier.sendMessage("⚠️ Тикер не найден в списке");
                    }
                    return;
                }
                notifier.sendMessage("📎 Пример команды:\n/untrack NOTUSDT 0.185");
                return;
            }

            if (parts[0].equalsIgnoreCase("/watchlist")) {
                notifier.sendMessage(watchlistService.getFormattedWatchlist());
                return;
            }

            if (parts[0].equalsIgnoreCase("/top")) {
                if (parts.length == 2) {
                    int limit = Integer.parseInt(parts[1]);
//                    notifier.sendMessage(watchlistService.getFormattedTopTickersList(limit));
                    watchlistService.sendTopTickersSafely(limit);
                }
            }

            if (parts[0].equalsIgnoreCase("/reset")) {
                watchlistService.resetWatchlist();
                notifier.sendMessage("Список отслеживания очищен.");
            }
        } catch (Exception e) {
            notifier.sendMessage("❌ Ошибка: " + e.getMessage());
            e.printStackTrace();
        }
    }
}