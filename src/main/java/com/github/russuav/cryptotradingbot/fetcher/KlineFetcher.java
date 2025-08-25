package com.github.russuav.cryptotradingbot.fetcher;

import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Component;
import com.github.russuav.cryptotradingbot.model.Candle;
import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Slf4j
@Component
public class KlineFetcher {

    public List<Candle> fetchKlines(String symbol, String interval, int limit) {
        String url = String.format("https://api.bybit.com/v5/market/kline" +
                        "?category=linear&interval=%s&limit=%d&symbol=%s",
                interval, limit, symbol.toUpperCase());
        String json = BybitApiClient.getJson(url, 5);

        if (json == null) {
            log.warn("❌ Не удалось получить свечи по {}", symbol);
            return Collections.emptyList();
        }

        try {
            return parseCandlesFromJson(json, symbol, interval);
        } catch (Exception e) {
            log.warn("❌ Ошибка парсинга свечей для {}: {}", symbol, e.getMessage());
            e.printStackTrace();
            return Collections.emptyList();
        }
    }

    private List<Candle> parseCandlesFromJson(String json, String symbol, String interval) {
        List<Candle> result = new ArrayList<>();
        JSONObject root = new JSONObject(json);
        JSONObject resultObj = root.optJSONObject("result");

        Object rawResult = root.opt("result");
        if (!(rawResult instanceof JSONObject)) {
            log.warn("⚠️ result не объект у {}\n{}", symbol, rawResult);
            return result;
        }

        if (resultObj == null || !resultObj.has("list")) {
            log.warn("⚠️ У {} ({} мин) нет доступных свечей", symbol, interval);
            return result;
        }

        int retCode = root.optInt("retCode", 0);
        if (retCode == 10006) {
            log.warn("⛔ Превышен лимит API для {} ({} мин)", symbol, interval);
            return result;
        }

        JSONArray list = resultObj.optJSONArray("list");
        if (list == null || list.isEmpty()) {
            log.warn("⚠️ Пустой массив свечей у {} ({} мин)", symbol, interval);
            return result;
        }

        for (int i = 0; i < list.length(); i++) {
            JSONArray kline = list.getJSONArray(i);
            long ts = Long.parseLong(kline.getString(0));
            double open = Double.parseDouble(kline.getString(1));
            double high = Double.parseDouble(kline.getString(2));
            double low = Double.parseDouble(kline.getString(3));
            double close = Double.parseDouble(kline.getString(4));
            double volume = Double.parseDouble(kline.getString(5));
            double turnOver = Double.parseDouble(kline.getString(6));
            result.add(new Candle(ts, open, high, low, close, volume, turnOver));
        }

        return result;
    }
}