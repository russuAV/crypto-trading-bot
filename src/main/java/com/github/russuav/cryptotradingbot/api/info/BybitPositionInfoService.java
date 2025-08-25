package com.github.russuav.cryptotradingbot.api.info;

import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;
import com.github.russuav.cryptotradingbot.config.EnvConfig;
import com.github.russuav.cryptotradingbot.model.Position;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class BybitPositionInfoService {
    private static final String POSITION_INFO_URL = EnvConfig.POSITION_INFO_URL;

    public Position getPositionInfo(String symbol) throws Exception {
        String query = String.format("category=linear&symbol=%s", symbol);

        JSONObject orderResponse = BybitApiClient.sendSignedGet(POSITION_INFO_URL, query);
        if (!"0".equals(orderResponse.optString("retCode"))) {
            log.warn("❗ Не удалось получить позицию по {}", symbol);

            return new Position(null, false, 0, 0,
                    0, 0, 0, null);
        }

        JSONArray positions = orderResponse.optJSONObject("result").optJSONArray("list");
        if (positions != null && !positions.isEmpty()) {
            JSONObject pos = positions.getJSONObject(0);
            String name = pos.optString("symbol", null);
            double size = pos.optDouble("size", 0.0);
            boolean isOpen = size > 0;
            double avgPrice = pos.optDouble("avgPrice", 0.0);
            double stopLoss = pos.optDouble("stopLoss", 0.0);
            double takeProfit = pos.optDouble("takeProfit", 0.0);
            double trailingStop = pos.optDouble("trailingStop", 0.0);
            String side = pos.optString("side", null);

            return new Position(name, isOpen, size, avgPrice, stopLoss, takeProfit, trailingStop, side);
        }

        return new Position(
                null,false, 0, 0, 0, 0, 0, null);
    }

    public List<Position> getAllPositions() throws Exception {
        List<Position> allPositions = new ArrayList<>();
        List<String> settleCoins = List.of("USDT", "USDC");

        for (String settleCoin : settleCoins) {
            String cursor = null;
            int pages = 0;

            do {
                String query = String.format("category=linear&settleCoin=%s", settleCoin);
                if (cursor != null && !cursor.isEmpty()) {
                    query += "&cursor=" + cursor;
                }

                JSONObject orderResponse = BybitApiClient.sendSignedGet(POSITION_INFO_URL, query);
                if (!"0".equals(orderResponse.optString("retCode"))) {
                    log.warn("❗ Не удалось получить позиции для {} (страница {}), {}",
                            settleCoin, pages, orderResponse);

                    break;
                }

                JSONObject result = orderResponse.optJSONObject("result");
                if (result == null) break;

                JSONArray positions = result.optJSONArray("list");
                cursor = result.optString("nextPageCursor", null);
                pages++;

                if (positions == null) continue;

                for (int i = 0; i < positions.length(); i++) {
                    JSONObject pos = positions.getJSONObject(i);
                    String name = pos.optString("symbol", null);
                    double size = pos.optDouble("size", 0.0);
                    boolean isOpen = size > 0;
                    double avgPrice = pos.optDouble("avgPrice", 0.0);
                    double stopLoss = pos.optDouble("stopLoss", 0.0);
                    double takeProfit = pos.optDouble("takeProfit", 0.0);
                    double trailingStop = pos.optDouble("trailingStop", 0.0);
                    String side = pos.optString("side", null);

                    allPositions.add(new Position(name, isOpen, size, avgPrice,
                            stopLoss, takeProfit, trailingStop, side));
                }

            } while (cursor != null && !cursor.isEmpty());
        }

        return allPositions;
    }
}