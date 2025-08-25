package com.github.russuav.cryptotradingbot.util;

import com.github.russuav.cryptotradingbot.telegram.TelegramNotifier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

@Component
@Slf4j
@RequiredArgsConstructor
public class HourlyEquityLogger {
    private final TelegramNotifier notifier;
    private double lastEquity = -1.0;
    private int lastHour = -1;

    public void log(double currentEquity) {
        ZoneId localZone = ZoneId.of("Asia/Yekaterinburg"); // или ZoneId.systemDefault()
        ZonedDateTime now = ZonedDateTime.now(localZone);
        int hour = now.getHour();

        if (hour != lastHour) {
            if (lastEquity > 0) {
                double delta = currentEquity - lastEquity;
                boolean alert = delta > 30;
                log.info("Час {} (локально): ΔPnL = {} (Equity = {})", hour, delta, currentEquity);
                if (alert) {
                    notifier.sendMessage("Портфель на демо вырос на " + delta + "$");
                }
                writeToCsv(now.toLocalDate(), hour, currentEquity, delta);
            } else {
                log.info("Час {} (локально): Начальный Equity = {}", hour, currentEquity);
            }

            lastEquity = currentEquity;
            lastHour = hour;
        }
    }

    private void writeToCsv(LocalDate date, int hour, double equity, double delta) {
        try (PrintWriter out = new PrintWriter(new FileWriter("equity_log.csv", true))) {
            out.printf("%s,%02d,%.2f,%.2f\n", date, hour, equity, delta);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
}
