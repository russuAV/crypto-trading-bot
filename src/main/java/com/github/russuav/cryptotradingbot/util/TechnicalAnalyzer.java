package com.github.russuav.cryptotradingbot.util;

import com.github.russuav.cryptotradingbot.config.BotStrategyConfig;
import com.github.russuav.cryptotradingbot.model.Candle;
import com.github.russuav.cryptotradingbot.service.MarketService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.ta4j.core.BarSeries;
import org.ta4j.core.BaseBar;
import org.ta4j.core.BaseBarSeriesBuilder;
import org.ta4j.core.indicators.ATRIndicator;
import org.ta4j.core.indicators.RSIIndicator;
import org.ta4j.core.indicators.helpers.ClosePriceIndicator;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

@Component
@Slf4j
public class TechnicalAnalyzer {

    public static double calculateATR(List<Candle> candles, int period) {
        if (candles == null || candles.size() < period) {
            throw new IllegalArgumentException(
                    String.format("Недостаточно данных. Нужно минимум %d свечей, получено %d",
                            period, candles == null ? 0 : candles.size())
            );
        }

        Duration timeframe;
        if (candles.size() >= 2) {
            long diff = candles.get(1).getTimestamp() - candles.get(0).getTimestamp();
            timeframe = Duration.ofMillis(diff);
        } else {
            timeframe = Duration.ofMinutes(15); // fallback
        }

        BarSeries series = new BaseBarSeriesBuilder()
                .withName("ATR_series")
                .build();

        for (Candle c : candles) {
            ZonedDateTime time = Instant.ofEpochMilli(c.getTimestamp()).atZone(ZoneId.of("UTC"));

            series.addBar(new BaseBar(
                    timeframe,
                    time,
                    c.getOpen(),
                    c.getHigh(),
                    c.getLow(),
                    c.getClose(),
                    c.getVolume()
            ));
        }

        try {
            ATRIndicator atr = new ATRIndicator(series, period);
            return atr.getValue(series.getEndIndex()).doubleValue();
        } catch (Exception e) {
            throw new RuntimeException("Ошибка расчета ATR: " + e.getMessage(), e);
        }
    }

    public static double calculateADX(List<Candle> candles, int period) {
        if (candles.size() < period + 1) {
            return 0.0;
        }

        List<Double> trList = new ArrayList<>();
        List<Double> plusDMList = new ArrayList<>();
        List<Double> minusDMList = new ArrayList<>();

        for (int i = 1; i < candles.size(); i++) {
            Candle prev = candles.get(i - 1);
            Candle curr = candles.get(i);

            double highDiff = curr.getHigh() - prev.getHigh();
            double lowDiff = prev.getLow() - curr.getLow();

            double plusDM = (highDiff > lowDiff && highDiff > 0) ? highDiff : 0;
            double minusDM = (lowDiff > highDiff && lowDiff > 0) ? lowDiff : 0;

            double tr = Math.max(curr.getHigh() - curr.getLow(),
                    Math.max(Math.abs(curr.getHigh() - prev.getClose()), Math.abs(curr.getLow() - prev.getClose())));

            plusDMList.add(plusDM);
            minusDMList.add(minusDM);
            trList.add(tr);
        }

        double smoothedTR = trList.subList(0, period).stream().mapToDouble(Double::doubleValue).sum();
        double smoothedPlusDM = plusDMList.subList(0, period).stream().mapToDouble(Double::doubleValue).sum();
        double smoothedMinusDM = minusDMList.subList(0, period).stream().mapToDouble(Double::doubleValue).sum();

        double plusDI = 100 * (smoothedPlusDM / smoothedTR);
        double minusDI = 100 * (smoothedMinusDM / smoothedTR);
        double dx = 100 * Math.abs(plusDI - minusDI) / (plusDI + minusDI);

        double adx = dx;
        for (int i = period + 1; i < candles.size() - 1; i++) {
            double tr = trList.get(i);
            double plusDM = plusDMList.get(i);
            double minusDM = minusDMList.get(i);

            smoothedTR = smoothedTR - (smoothedTR / period) + tr;
            smoothedPlusDM = smoothedPlusDM - (smoothedPlusDM / period) + plusDM;
            smoothedMinusDM = smoothedMinusDM - (smoothedMinusDM / period) + minusDM;

            plusDI = 100 * (smoothedPlusDM / smoothedTR);
            minusDI = 100 * (smoothedMinusDM / smoothedTR);
            dx = 100 * Math.abs(plusDI - minusDI) / (plusDI + minusDI);

            adx = (adx * (period - 1) + dx) / period; // EMA-style
        }

        return adx;
    }

    public static double calculateRSI(List<Candle> candles, int period, int interval) {
        BarSeries series = new BaseBarSeriesBuilder().withName("rsiSeries").build();
        for (Candle c : candles) {
            ZonedDateTime time = Instant.ofEpochMilli(c.getTimestamp())
                    .atZone(ZoneId.of("UTC"));
            series.addBar(new BaseBar(
                    Duration.ofMinutes(interval),
                    time,
                    c.getOpen(),
                    c.getHigh(),
                    c.getLow(),
                    c.getClose(),
                    c.getVolume()
            ));
        }
        // Если данных меньше периода — ничего не считаем
        if (series.getBarCount() < period) {
            return 0.0;
        }
        // RSI на основе закрытий
        ClosePriceIndicator close = new ClosePriceIndicator(series);
        RSIIndicator rsi = new RSIIndicator(close, period);
        return rsi.getValue(series.getEndIndex()).doubleValue();
    }

    public static double calculateSma(List<Double> values, int period) {
        if (values == null || values.size() < period) {
            return Double.NaN;
        }
        double sum = 0.0;
        for (int i = values.size() - period; i < values.size(); i++) {
            sum += values.get(i);
        }
        return sum / period;
    }

    public static double calculateEma(List<Double> values, int period) {
        if (values.size() < period) {
            return Double.NaN;
        }
        double k = 2.0 / (period + 1);
        double ema = values.subList(0, period).stream()
                .mapToDouble(Double::doubleValue)
                .average()
                .orElse(Double.NaN);
        for (int i = period; i < values.size(); i++) {
            ema = values.get(i) * k + ema * (1 - k);
        }
        return ema;
    }

    public double calculateVolumeOscillator(List<Double> volumeSeries, int shortPeriod, int longPeriod) {
        double emaShort = calculateEma(volumeSeries, shortPeriod);
        double emaLong = calculateEma(volumeSeries, longPeriod);
        if (Double.isNaN(emaShort) || Double.isNaN(emaLong) || emaLong == 0.0) {
            return Double.NaN;
        }
        return (emaShort - emaLong) / emaLong * 100.0;
    }

    public BarSeries createBarSeries(String symbol, List<Candle> candles) {
        BarSeries series = new BaseBarSeriesBuilder().withName(symbol).build();
        for (Candle c : candles) {
            ZonedDateTime time = Instant.ofEpochMilli(c.getTimestamp()).atZone(ZoneId.of("UTC"));
            series.addBar(new BaseBar(BotStrategyConfig.EMA_DURATION, time,
                    c.getOpen(), c.getHigh(), c.getLow(), c.getClose(), c.getVolume()));
        }
        return series;
    }

    public static boolean isBTCtrending(MarketService marketService) {
        List<Candle> candles = marketService.getRecentCandles("BTCUSDT", "15", 80);
        if (candles.size() < BotStrategyConfig.EMA_SLOW + 2) return false;

        candles.sort(Comparator.comparingLong(Candle::getTimestamp));
        List<Candle> closed15 = candles.subList(0, candles.size() - 1);
        double adx = TechnicalAnalyzer.calculateADX(closed15, 14);
        if (adx > 25) return true;

        return false;
    }

    public static boolean isVolumeSpike(List<Candle> candles) {
        Candle lastClosedCandle = candles.getLast();
        double avgVol = candles.stream().mapToDouble(Candle::getVolume).average().orElse(0.0);
        double lastVolume = lastClosedCandle.getVolume();
        return lastVolume > (avgVol * BotStrategyConfig.VOLUME_SPIKE_MULTIPLIER);
    }
}