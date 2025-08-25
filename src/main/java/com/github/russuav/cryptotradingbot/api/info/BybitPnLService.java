package com.github.russuav.cryptotradingbot.api.info;

import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;
import com.github.russuav.cryptotradingbot.config.EnvConfig;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Service;

import java.io.FileWriter;
import java.io.IOException;

@Service
@Slf4j
public class BybitPnLService {
    private static final String CLOSED_PNL = EnvConfig.CLOSED_PNL;

    public JSONObject getClosePnlPage(String cursor) throws Exception {
        StringBuilder query = new StringBuilder("category=linear&limit=100");
        if (cursor != null && !cursor.isEmpty()) {
            query.append("&cursor=").append(cursor);
        }

        JSONObject response = BybitApiClient.sendSignedGet(CLOSED_PNL, query.toString());
        if (!"0".equals(response.optString("retCode"))) {
            log.warn("❗ Не удалось получить информацию по закрытым сделкам для");
        }

        return new JSONObject(response.toString());
    }

    public JSONArray getAllClosedPnL() throws Exception {
        JSONArray allData = new JSONArray();
        String cursor = "";

        do {
            JSONObject response = getClosePnlPage(cursor);
            JSONArray list = response.optJSONObject("result").optJSONArray("list");
            if (list != null) {
                for (int i = 0; i < list.length(); i++) {
                    allData.put(list.getJSONObject(i));
                }
            }
            cursor = response.optJSONObject("result").optString("nextPageCursor", null);
        } while (cursor != null && !cursor.isEmpty());

        return allData;
    }

    public void writeClosedPnLToCsv(JSONArray data, String filePath) throws IOException {
        FileWriter writer = new FileWriter(filePath);
        writer.append("symbol,side,pnl,entryPrice,qty,exitPrice,createdTime,updatedTime\n");

        for (int i = 0; i < data.length(); i++) {
            JSONObject obj = data.getJSONObject(i);

            String symbol = obj.optString("symbol");
            String side = obj.optString("side");
            String pnl = obj.optString("closedPnl");
            String entryPrice = obj.optString("avgEntryPrice");
            String size = obj.optString("qty");
            String exitPrice = obj.optString("avgExitPrice");
            String createdTime = obj.optString("createdTime");
            String updatedTime = obj.optString("updatedTime");

            writer.append(String.format("%s,%s,%s,%s,%s,%s,%s,%s\n",
                    symbol, side, pnl, entryPrice, size, exitPrice, createdTime, updatedTime));
        }

        writer.flush();
        writer.close();
    }
}