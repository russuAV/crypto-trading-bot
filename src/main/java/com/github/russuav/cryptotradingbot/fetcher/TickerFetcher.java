package com.github.russuav.cryptotradingbot.fetcher;

import com.github.russuav.cryptotradingbot.config.EnvConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Component;
import com.github.russuav.cryptotradingbot.telegram.TelegramNotifier;
import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;


import java.util.*;

@Slf4j
@Component
@RequiredArgsConstructor
public class TickerFetcher {
    private final TelegramNotifier notifier;

    private static final String TICKERS_URL = EnvConfig.TICKERS_URL;

    public List<String> fetchTopTickers(int limit) {
        String json = BybitApiClient.getJson(TICKERS_URL, 3);

        if (json == null) {
            log.info("❌ Не удалось получить тикеры с Bybit");
            notifier.sendError(new RuntimeException("❌ Не удалось получить тикеры с Bybit"));
            return Collections.emptyList();
        }
        try {
            JSONObject root = new JSONObject(json);
            JSONArray list = root.getJSONObject("result").getJSONArray("list");

            Map<String, Double> volumeMap = new HashMap<>();
            for (int j = 0; j < list.length(); j++) {
                JSONObject obj = list.getJSONObject(j);
                String symbol = obj.getString("symbol");
                double volume = Double.parseDouble(obj.getString("turnover24h"));
                if (volume >= 500_000) {
                    volumeMap.put(symbol, volume);
                }
            }

            return volumeMap.entrySet().stream()
                    .sorted((a, b) -> Double.compare(b.getValue(), a.getValue()))
                    .limit(limit)
                    .map(Map.Entry::getKey)
                    .toList();

        } catch (Exception e) {
            notifier.sendError(e);
            System.out.println("❌ Ошибка при парсинге JSON тикеров: " + e.getMessage());
            e.printStackTrace();
            return Collections.emptyList();
        }
    }
}