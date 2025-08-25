package com.github.russuav.cryptotradingbot.config;

import io.github.cdimascio.dotenv.Dotenv;

import java.time.Duration;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class BotStrategyConfig {
    private static final Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();

    // EMA config
    public static final int EMA_FAST = 9;
    public static final int EMA_SLOW = 26;
    public static final Duration EMA_DURATION = Duration.ofMinutes(15);

    // ADX config
    public static final int ADX_PERIOD = 14;
    public static final double ADX_THRESHOLD = 25.0;

    // ATR config
    public static final int ATR_PERIOD = 14;
    public static final double MIN_ATR_RATIO = 0.005;
    public static final double MAX_ATR_RATIO = 0.03;

    // Volume Oscillator
    public static final int SHORT_VOL_PERIOD = 10;
    public static final int LONG_VOL_PERIOD = 50;
    public static final double VOL_OSC_THRESHOLD = 20.0;
    public static final double VOLUME_SPIKE_MULTIPLIER = 10.0;

    // Threading and limits
    public static final int THREAD_POOL_SIZE = 6;
    public static final double CANDLE_RATE_LIMIT = 20.0;
    public static final double ORDER_RATE_LIMIT = 9.0;


    // Candles
    public static final int CANDLE_LIMIT = 80;
    public static final String timeframes = "15"; //


    // Date formatter
    public static final DateTimeFormatter TS_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").withZone(ZoneId.of("UTC"));


    // TakeProfit mode
    public static final boolean USE_INLINE_TP =
            Boolean.parseBoolean(dotenv.get("USE_INLINE_TP", "false"));

    // Monitoring mode
    public static final boolean USE_MONITORING = Boolean.parseBoolean(dotenv.get(
            "USE_MONITORING", "false"));
}