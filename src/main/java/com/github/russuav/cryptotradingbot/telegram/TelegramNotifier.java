package com.github.russuav.cryptotradingbot.telegram;

import com.github.russuav.cryptotradingbot.config.EnvConfig;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Component
public class TelegramNotifier {
    private static final String TELEGRAM_TOKEN = EnvConfig.TELEGRAM_TOKEN;
    private static final String TELEGRAM_CHAT_ID = EnvConfig.TELEGRAM_CHAT_ID;

    public void sendMessage(String message) {
        try {
            String urlString = "https://api.telegram.org/bot" + TELEGRAM_TOKEN + "/sendMessage?chat_id="
                    + TELEGRAM_CHAT_ID + "&text=" + URLEncoder.encode(message, StandardCharsets.UTF_8);

            HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
            conn.setRequestMethod("GET");
            conn.getInputStream();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void sendError(Throwable e) {
        StringBuilder errorMessage = new StringBuilder("❌ Ошибка в CryptoTracker:\n");
        errorMessage.append(e.getClass().getSimpleName()).append(": ").append(e.getMessage()).append("\n");

        for (StackTraceElement el : e.getStackTrace()) {
            errorMessage.append(" at ").append(el.toString()).append("\n");
            if (errorMessage.length() > 3500) break; // ограничим размер, чтобы Telegram принял
        }

        sendMessage(errorMessage.toString());
    }

    public String getBotToken() {
        return TELEGRAM_TOKEN;
    }
}
