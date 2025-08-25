package com.github.russuav.cryptotradingbot.api.info;


import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;
import com.github.russuav.cryptotradingbot.config.EnvConfig;
import com.github.russuav.cryptotradingbot.model.SymbolTradingLimits;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
public class BybitLimitsService {

    private static final String LIMITS_URL = EnvConfig.LIMITS_URL;
    private final Map<String, SymbolTradingLimits> limitsMap = new HashMap<>();

    @PostConstruct
    public void init() {
        try {
            loadAll();
        } catch (Exception e) {
            log.error("❌ Ошибка инициализации лимитов: {}", e.getMessage(), e);
        }
    }

    private void loadAll() throws Exception {
        String cursor = null;
            int totalCount = 0;

            do {
                String url = LIMITS_URL + (cursor != null ? "&cursor=" + cursor : "");
                String json = BybitApiClient.getJson(url, 3);
                if (json == null) {
                    throw new IllegalStateException("Пустой ответ от Bybit");
                }

                JSONObject root = new JSONObject(json);

                int retCode = root.optInt("retCode", -1);
                if (retCode != 0) {
                    String msg = root.optString("retMsg", "unknown");
                    throw new IllegalStateException("Ошибка при получении лимитов: " + retCode + " " + msg);
                }

                JSONObject result = root.getJSONObject("result");
                JSONArray list = result.getJSONArray("list");
                cursor = result.optString("nextPageCursor", null);

                for (int i = 0; i < list.length(); i++) {
                    JSONObject obj = list.getJSONObject(i);
                    String symbol = obj.getString("symbol");

                    JSONObject lotSizeFilter = obj.getJSONObject("lotSizeFilter");
                    double maxQty = Double.parseDouble(lotSizeFilter.getString("maxMktOrderQty"));
                    double qtyStep = Double.parseDouble(lotSizeFilter.getString("qtyStep"));

                    JSONObject priceFilter = obj.getJSONObject("priceFilter");
                    double tickSize = Double.parseDouble(priceFilter.getString("tickSize"));

                    limitsMap.put(symbol, new SymbolTradingLimits(symbol, maxQty, qtyStep, tickSize));
                    totalCount++;
                }
            } while (cursor != null && !cursor.isEmpty());

            log.info("✅ Загружены лимиты для {} токенов", totalCount);
    }

    public SymbolTradingLimits getLimitsWithRetries(String symbol, int attempts) {
        long delay = 200L;
        for (int i = 1; i <= attempts; i++) {
            try {
                SymbolTradingLimits limits = limitsMap.get(symbol);
                if (limits != null) return limits;

                // пробуем загрузить лимиты и проверить снова
                loadAll();
                limits = limitsMap.get(symbol);
                if (limits != null) return limits;

                log.warn("⚠ Не удалось получить лимиты для {} (попытка {}/{})", symbol, i, attempts);
                Thread.sleep(delay);
                delay = Math.min(delay * 2, 3000L);
            } catch (Exception e) {
                log.error("❌ Ошибка при получении лимитов для {}: {}", symbol, e.getMessage());
            }
        }

        log.error("❌ Все попытки получить лимиты для {} исчерпаны", symbol);
        return null;
    }

    public boolean isLoaded() {
        return !limitsMap.isEmpty();
    }
}