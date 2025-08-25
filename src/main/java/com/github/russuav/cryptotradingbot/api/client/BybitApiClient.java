package com.github.russuav.cryptotradingbot.api.client;

import com.github.russuav.cryptotradingbot.config.EnvConfig;
import com.github.russuav.cryptotradingbot.util.RequestCounter;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Slf4j
public class BybitApiClient {
    private static final String API_KEY = EnvConfig.API_KEY;
    private static final String API_SECRET = EnvConfig.API_SECRET;
    private static final String BASE_URL = EnvConfig.BASE_URL;
    private static final String RECV_WINDOW = EnvConfig.RECV_WINDOW;

    private static final HttpClient client = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_2)
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    public static String createSignature(String payload) throws Exception {
        Mac hmacSha256 = Mac.getInstance("HmacSHA256");
        SecretKeySpec secretKeySpec = new SecretKeySpec(
                API_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        hmacSha256.init(secretKeySpec);

        byte[] hash = hmacSha256.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        StringBuilder hexString = new StringBuilder();
        for (byte b : hash) {
            hexString.append(String.format("%02x", b));
        }

        return hexString.toString();
    }

    public static String getJson(String url, int attempts) {
        RequestCounter.increment();

        for (int i = 1; i <= attempts; i++) {
            try {
                HttpRequest request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .header("User-Agent", "Mozilla/5.0 (compatible; CryptoTrackerBot/1.0)")
                        .timeout(Duration.ofSeconds(10))
                        .GET()
                        .build();

                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

                int status = response.statusCode();
                String body = response.body();
                String contentType = response.headers()
                        .firstValue("Content-Type").orElse("");

                boolean isJson = contentType.contains("application/json");

                if (status == 200 && isJson && body != null && !body.isBlank()) {
                    JSONObject root = new JSONObject(body);
                    int retCode = root.optInt("retCode", 0);
                    if (retCode == 10006) {
                        log.warn("⛔ Попытка {}: превышен лимит API (retCode 10006) для {}", i, url);
                        Thread.sleep(3000 + i * 1000);
                        continue;
                    }
                    return body;
                }

                if (status == 429) {
                    log.warn("⛔ 429 Too Many Requests на попытке {} для {}", i, url);
                    Thread.sleep(2000 + i * 1000); // увеличить задержку с каждой попыткой
                    continue;
                }

                if (status >= 500) {
                    log.warn("⚠️ Серверная ошибка {} на попытке {} для {}", status, i, url);
                    Thread.sleep(1000 + i * 500);
                    continue;
                }

                log.warn("⚠️ Попытка {}: неожиданный статус {} от {} (тип: {})",
                        i, status, url, contentType);

            } catch (IOException e) {
                String msg = e.getMessage().toLowerCase();
                if (msg.contains("timed out") || msg.contains("connection reset") || msg.contains("eof")) {
                    log.warn("🔁 Попытка {}: временная ошибка подключения к {}: {}", i, url, msg);
                } else {
                    log.error("❌ Попытка {}: IOException при запросе к {}: {}", i, url, msg);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.error("🛑 Поток был прерван при запросе к {} (попытка {})", url, i);

                return null;
            }

            try {
                Thread.sleep(1000 + i * 300); // немного увеличивать задержку
            } catch (InterruptedException ignored) {
            }
        }

        log.error("❌ Все {} попыток получить JSON с {} провалились", attempts, url);
        return null;
    }

    public static HttpResponse<String> sendRequest(HttpRequest request) {
        RequestCounter.increment();
        for (int i = 1; i <= 3; i++) {
            try {
                HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
                int status = response.statusCode();
                if (status == 200) return response;
                if (status == 429) {
                    log.warn("⚠️ Получен 429 Too Many Requests. Попытка {}", i);
                    Thread.sleep(1000 * i);
                } else {
                    log.warn("⚠️ Попытка {}: статус {}. Ответ: {}", i, status, response.body());
                }
            } catch (Exception e) {
                log.error("❌ Попытка {}: ошибка при отправке запроса: {}", i, e.getMessage());
            }
        }
        return null;
    }

    public static JSONObject sendSignedPost(String endpoint, JSONObject body) throws Exception {
        long timestamp = System.currentTimeMillis();
        String origin = timestamp + API_KEY + RECV_WINDOW + body.toString();
        String sign = createSignature(origin);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + endpoint))
                .timeout(Duration.ofSeconds(10))
                .header("X-BAPI-API-KEY", API_KEY)
                .header("X-BAPI-SIGN", sign)
                .header("X-BAPI-TIMESTAMP", String.valueOf(timestamp))
                .header("X-BAPI-RECV-WINDOW", RECV_WINDOW)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();

        HttpResponse<String> response = BybitApiClient.sendRequest(request);
        if (response == null || response.body() == null || response.body().isBlank()) {
            throw new IOException("❌ Пустой или невалидный ответ от Bybit (POST " + endpoint + ")");
        }

        return new JSONObject(response.body());
    }

    public static JSONObject sendSignedGet(String endpoint, String query) throws Exception {
        long timestamp = System.currentTimeMillis();
        String origin = timestamp + API_KEY + RECV_WINDOW + query;
        String sign = createSignature(origin);

        String fullUrl = BASE_URL + endpoint + "?" + query;

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(fullUrl))
                .timeout(Duration.ofSeconds(10))
                .header("X-BAPI-API-KEY", API_KEY)
                .header("X-BAPI-SIGN", sign)
                .header("X-BAPI-TIMESTAMP", String.valueOf(timestamp))
                .header("X-BAPI-RECV-WINDOW", RECV_WINDOW)
                .header("Content-Type", "application/json")
                .GET()
                .build();

        HttpResponse<String> response = BybitApiClient.sendRequest(request);
        if (response == null || response.body() == null || response.body().isBlank()) {
            throw new IOException("❌ Пустой или невалидный ответ от Bybit (GET " + fullUrl + ")");
        }

        return new JSONObject(response.body());
    }
}