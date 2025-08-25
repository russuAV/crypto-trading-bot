package com.github.russuav.cryptotradingbot.service;

import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;
import com.github.russuav.cryptotradingbot.fetcher.KlineFetcher;
import com.github.russuav.cryptotradingbot.fetcher.TickerFetcher;
import com.github.russuav.cryptotradingbot.model.Candle;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Data
@RequiredArgsConstructor
@Service
@Slf4j
public class MarketService {
    private final TickerFetcher tickerFetcher;
    private final KlineFetcher klineFetcher;
    private final Map<String, Map<String, Integer>> heatMap = new HashMap<>();
    private final Map<String, Map<String, Integer>> redNonOverheatedCounter = new HashMap<>();
    private final Map<String, Map<String, Integer>> skipCounter = new HashMap<>();

    public List<String> getTopSymbols(int limit) {
        return tickerFetcher.fetchTopTickers(limit);
    }

    public List<Candle> getRecentCandles(String symbol, String interval, int limit) {
        return klineFetcher.fetchKlines(symbol, interval, limit);
    }

    public List<String> findMatchingTickers(String prefix) {
        List<String> allTickers = tickerFetcher.fetchTopTickers(200);
        return allTickers.stream()
                .filter(t -> t.toUpperCase().startsWith(prefix))
                .limit(10)
                .toList();
    }

    public double getLastPrice(String symbol) {
        String url = "https://api.bybit.com/v5/market/tickers?category=linear&symbol=" + symbol;
        String json = BybitApiClient.getJson(url, 2);
        if (json == null || json.isBlank()) {
            log.warn("⚠ Не удалось получить цену для {}", symbol);
            return -1;
        }

        JSONObject root = new JSONObject(json);
        if (root.optInt("retCode", -1) != 0) {
            log.warn("⚠ Bybit вернул ошибку для {}: {}", symbol, root.optString("retMsg"));
            return -1;
        }

        JSONArray list = root.getJSONObject("result").getJSONArray("list");
        return Double.parseDouble(list.getJSONObject(0).getString("lastPrice"));
    }

    public Map<String, Double> getAllLastPrices() throws Exception {
        JSONObject response = BybitApiClient.sendSignedGet("/v5/market/tickers",
                "category=linear");

        Map<String, Double> prices = new HashMap<>();

        if (!"0".equals(response.optString("retCode"))) return prices;

        JSONArray result = response.optJSONObject("result").getJSONArray("list");
        for (int i = 0; i < result.length(); i++) {
            JSONObject ticker = result.getJSONObject(i);
            String symbol = ticker.getString("symbol");
            double lastPrice = ticker.optDouble("lastPrice", -1);
            prices.put(symbol, lastPrice);
        }

        return prices;
    }
}