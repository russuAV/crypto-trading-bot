package com.github.russuav.cryptotradingbot.backtest;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBar;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.indicators.EMAIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;
import com.github.russuav.cryptotradingbot.model.Candle;
import com.github.russuav.cryptotradingbot.service.MarketService;
import com.github.russuav.cryptotradingbot.util.TechnicalAnalyzer;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
public class EmaRsiAtrBacktest {
    private static final int WINDOW = 12 * 4;           // 6h × 4 = 24 bars
    private static final int LOOKAHEAD = WINDOW;       // exit search within same window
    private static final double TRADE_USD = 100;
    private static final double COMMISSION = 0.0004;

    // EMA parameters
    private static final int EMA_FAST = 12;
    private static final int EMA_SLOW = 55;

    // RSI parameters
    private static final int RSI_PERIOD = 14;
    private static final double RSI_THRESHOLD = 45;

    private static final DateTimeFormatter TS_FMT = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.of("UTC"));

    @Data
    public static class Result {
        private final double tpMult, slMult;
        private final int totalTrades, wins, losses, skipped;
        private final double totalPnl, avgPnl;

        public Result(double tp, double sl, int tot, int w, int l, int sk, double pnl) {
            tpMult = tp;
            slMult = sl;
            totalTrades = tot;
            wins = w;
            losses = l;
            skipped = sk;
            totalPnl = pnl;
            avgPnl = tot > 0 ? pnl / tot : 0.0;
        }
    }

    public static void run(MarketService market) {
        List<String> symbols = market.getTopSymbols(50);
        Map<String, List<Candle>> cache = new ConcurrentHashMap<>();
        int needed = 20 * 24 * 4; // 2 days = 192 bars
        symbols.forEach(sym -> {
            List<Candle> c = market.getRecentCandles(sym, "15", needed);
            if (c.size() >= RSI_PERIOD + WINDOW) {
                c.sort(Comparator.comparingLong(Candle::getTimestamp));
                cache.put(sym, c);
            }
        });

        List<Double> tpMultipliers = Arrays.asList(1.0, 1.5, 2.0, 2.5, 3.0);
        List<Double> slMultipliers = Arrays.asList(1.0, 1.5, 2.0, 2.5, 3.0);


        List<Result> results = new ArrayList<>();
        for (double tpMul : tpMultipliers) {
            for (double slMul : slMultipliers) {
                int totalTrades = 0, wins = 0, losses = 0, skipped = 0;
                double totalPnl = 0.0;
                for (Map.Entry<String, List<Candle>> e : cache.entrySet()) {
                    Result r = backtestSymbol(e.getKey(), e.getValue(), tpMul, slMul);
                    totalTrades += r.getTotalTrades();
                    wins += r.getWins();
                    losses += r.getLosses();
                    skipped += r.getSkipped();
                    totalPnl += r.getTotalPnl();
                }
                results.add(new Result(tpMul, slMul, totalTrades, wins, losses, skipped, totalPnl));
            }
        }

        results.stream()
                .sorted(Comparator.comparingDouble(Result::getTotalPnl).reversed())
                .forEach(r -> System.out.printf(
                        "TP×%.1f SL×%.1f | Trades=%4d Wins=%3d Losses=%3d Skipped=%3d PnL=%8.2f Avg=%.2f%n",
                        r.getTpMult(), r.getSlMult(),
                        r.getTotalTrades(), r.getWins(), r.getLosses(), r.getSkipped(),
                        r.getTotalPnl(), r.getAvgPnl()));
    }

    private static Result backtestSymbol(String symbol, List<Candle> candles, double tpMul, double slMul) {
        int wins = 0, losses = 0, skipped = 0;
        double pnl = 0.0;
        int n = candles.size();
        BarSeries series = new BaseBarSeriesBuilder().withName(symbol).build();
        for (Candle c : candles) {
            ZonedDateTime t = Instant.ofEpochMilli(c.getTimestamp()).atZone(ZoneId.of("UTC"));
            series.addBar(new BaseBar(Duration.ofMinutes(15), t,
                    c.getOpen(), c.getHigh(), c.getLow(), c.getClose(), c.getVolume()));
        }
        ClosePriceIndicator close = new ClosePriceIndicator(series);
        EMAIndicator fastEma = new EMAIndicator(close, EMA_FAST);
        EMAIndicator slowEma = new EMAIndicator(close, EMA_SLOW);

        for (int start = 0; start + WINDOW < n; start += WINDOW) {
            int end = start + WINDOW - 1;
            double fv = fastEma.getValue(start).doubleValue();
            double sv = slowEma.getValue(start).doubleValue();
            if (fv <= sv) continue;

            Integer entryIdx = null;
            for (int k = start; k < start + WINDOW; k++) {
                Candle ck = candles.get(k);
                if (ck.getClose() >= ck.getOpen()) {
                    continue;
                }
                if (k <= RSI_PERIOD) continue;
                List<Candle> rsiSlice = candles.subList(k - 18, k + 1);
                double rsi = TechnicalAnalyzer.calculateRSI(rsiSlice, RSI_PERIOD, 15);
                if (rsi <= 50 && rsi > 30) {
                    Candle afterCk = candles.get(k + 1);
                    if (afterCk.getClose() <= ck.getOpen()) {
                        continue;
                    }
                    entryIdx = k + 2;
                    break;
                }
            }
            if (entryIdx == null || entryIdx > end) {
//                skipped++;
                continue;
            }

            double entryPrice = candles.get(entryIdx).getOpen();
            List<Candle> atrSlice = candles.subList(entryIdx - RSI_PERIOD, entryIdx + 1);
            double atr = TechnicalAnalyzer.calculateATR(atrSlice, RSI_PERIOD);
            if (atr <= 0) {
//                skipped++;
                continue;
            }
            double tp = entryPrice + atr * tpMul;
            double sl = entryPrice - atr * slMul;
            double qty = TRADE_USD / entryPrice;

            boolean hitTP = false, hitSL = false;
            int exitIdx = -1;
            for (int j = entryIdx; j <= end; j++) {
                Candle cj = candles.get(j);
                if (cj.getLow() <= sl) {
                    hitSL = true;
                    exitIdx = j;
                    break;
                }
                if (cj.getHigh() >= tp) {
                    hitTP = true;
                    exitIdx = j;
                    break;
                }
            }
            if (!hitTP && !hitSL) {
                skipped++;
                continue;
            }
            double exitPrice = hitTP ? tp : sl;
            double gross = (exitPrice - entryPrice) * qty;
            double comm = (entryPrice * qty + exitPrice * qty) * COMMISSION;
            double net = gross - comm;
            pnl += net;
            if (hitTP) wins++;
            else losses++;

            String entryTime = TS_FMT.format(Instant.ofEpochMilli(candles.get(entryIdx).getTimestamp()));
            String exitTime = TS_FMT.format(Instant.ofEpochMilli(candles.get(exitIdx).getTimestamp()));
            System.out.printf("%s TP×%.1f SL×%.1f | %s -> %s | PnL=%.2f%n",
                    symbol, tpMul, slMul, entryTime, exitTime, net);
        }
        return new Result(tpMul, slMul, wins + losses, wins, losses, skipped, pnl);
    }
}