package com.github.russuav.cryptotradingbot;

import com.github.russuav.cryptotradingbot.api.info.BybitAccountService;
import com.github.russuav.cryptotradingbot.api.monitoring.PositionMonitorService;
import com.github.russuav.cryptotradingbot.api.trade.BybitPositionService;
import com.github.russuav.cryptotradingbot.config.BotStrategyConfig;
import com.github.russuav.cryptotradingbot.service.MarketService;
import com.github.russuav.cryptotradingbot.service.watchlist.WatchlistService;
import com.github.russuav.cryptotradingbot.service.watchlist.WatchlistStorageService;
import com.github.russuav.cryptotradingbot.strategy.EmaBtcAdxVolOsc;
import com.github.russuav.cryptotradingbot.strategy.EmaVolOsc;
import com.github.russuav.cryptotradingbot.telegram.TelegramMessageReceiver;
import com.github.russuav.cryptotradingbot.telegram.TelegramNotifier;
import com.github.russuav.cryptotradingbot.util.HourlyEquityLogger;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
@SpringBootApplication
@RequiredArgsConstructor
public class CryptoTradingBotApplication {
    private final EmaVolOsc emaVolOsc;
    private final EmaBtcAdxVolOsc emaBtcAdxVolOsc;
    private final TelegramNotifier notifier;
    private final WatchlistService watchlistService;
    private final PositionMonitorService positionMonitorService;
    private final TelegramMessageReceiver receiver;
    private final HourlyEquityLogger equityLogger;
    private final BybitAccountService bybitAccountService;
    private final WatchlistStorageService watchlistStorageService;
    private final MarketService marketService;
    private final BybitPositionService bybitPositionService;

    public static void main(String[] args) {
        SpringApplication.run(CryptoTradingBotApplication.class, args);
    }

    @PostConstruct
    public void startBot() throws Exception {

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            log.info("🛑 Завершение работы, сохраняем watchlist...");
            watchlistStorageService.saveWatchlistToFile(watchlistService.getTrackedLevels());
        }));

//        receiver.start();
        notifier.sendMessage("Трекер запущен ✅");

        emaVolOsc.runWithPreciseStart();

        ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
        executor.scheduleAtFixedRate(() -> {
            try {
                double equity = bybitAccountService.getWalletInfo();
                equityLogger.log(equity);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }, 0, 1, TimeUnit.HOURS);


        if (BotStrategyConfig.USE_MONITORING) {
            ScheduledExecutorService monitoringExecutor =
                    Executors.newScheduledThreadPool(4);
            monitoringExecutor.scheduleAtFixedRate(() -> {
                try {
                    positionMonitorService.monitorOpenPositions();
                } catch (Exception e) {
                    log.error("Ошибка мониторинга: {}", e.getMessage());
                }
            }, 0, 30, TimeUnit.SECONDS);
        }
    }
}