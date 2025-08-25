package com.github.russuav.cryptotradingbot.config;

import io.github.cdimascio.dotenv.Dotenv;

public class EnvConfig {
    private static final Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();

    // Bybit
    public static final String API_KEY = dotenv.get("API_KEY");
    public static final String API_SECRET = dotenv.get("API_SECRET");
    public static final String TRADE_AMOUNT = dotenv.get("TRADE_AMOUNT");
    public static final String BASE_URL = dotenv.get("BASE_URL");
    public static final String MAKE_ORDER_URL = dotenv.get("MAKE_ORDER_URL");
    public static final String RECV_WINDOW = "5000";
    public static final String TICKERS_URL = dotenv.get("TICKERS_URL");
    public static final String POSITION_INFO_URL = dotenv.get("POSITION_INFO_URL");
    public static final String SET_STOP_URL = dotenv.get("SET_STOP_URL");
    public static final String WALLET_BALANCE = dotenv.get("WALLET_BALANCE");
    public static final String LIMITS_URL = dotenv.get("LIMITS_URL");
    public static final String CLOSED_PNL = dotenv.get("CLOSED_PNL");


    // Telegram
    public static final String TELEGRAM_TOKEN = dotenv.get("TELEGRAM_TOKEN");
    public static final String TELEGRAM_CHAT_ID = dotenv.get("TELEGRAM_CHAT_ID");

    public static final String HALF_CLOSED_PATH = dotenv.get("HALF_CLOSED_PATH");
    public static final String FILE_PATH = dotenv.get("FILE_PATH");

}