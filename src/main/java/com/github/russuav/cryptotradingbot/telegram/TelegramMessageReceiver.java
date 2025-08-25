package com.github.russuav.cryptotradingbot.telegram;

import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Timer;
import java.util.TimerTask;

@Slf4j
@Component
public class TelegramMessageReceiver {
    private final TelegramCommandHandler commandHandler;
    private final String botToken;
    private long lastUpdateId = 0;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public TelegramMessageReceiver(TelegramNotifier notifier, TelegramCommandHandler commandHandler) {
        this.commandHandler = commandHandler;
        this.botToken = notifier.getBotToken();
    }

    public void start() {
        Timer timer = new Timer();
        timer.scheduleAtFixedRate(new TimerTask() {
            public void run() {
                try {
                    String url = "https://api.telegram.org/bot" + botToken + "/getUpdates?offset=" + (lastUpdateId + 1);
                    HttpRequest request = HttpRequest.newBuilder()
                            .uri(URI.create(url))
                            .timeout(Duration.ofSeconds(10))
                            .GET()
                            .build();

                    HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

                    if (response.statusCode() != 200) {
                        log.warn("❌ Telegram API вернул ошибку: HTTP {} {}", response.statusCode(), response);
                        return;
                    }

                    String responseBody = response.body();
                    if (responseBody == null || responseBody.isEmpty()) {
                        log.warn("⚠️ Пустой ответ от Telegram API");
                        return;
                    }

                    JSONObject root = new JSONObject(responseBody);
                    JSONArray result = root.getJSONArray("result");

                    for (int i = 0; i < result.length(); i++) {
                        JSONObject update = result.getJSONObject(i);
                        lastUpdateId = update.getLong("update_id");

                        if (update.has("message")) {
                            JSONObject message = update.getJSONObject("message");
                            if (message.has("text")) {
                                String text = message.getString("text");
                                commandHandler.handle(text);
                            }
                        }
                    }

                } catch (Exception e) {
                    log.warn("❌ Ошибка Telegram receiver: {}", e.getMessage());
                }
            }
        }, 0, 3000);
    }
}