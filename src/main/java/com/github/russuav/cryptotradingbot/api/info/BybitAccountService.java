package com.github.russuav.cryptotradingbot.api.info;

import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;
import com.github.russuav.cryptotradingbot.config.EnvConfig;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class BybitAccountService {
    private static final String WALLET_BALANCE = EnvConfig.WALLET_BALANCE;

    public double getWalletInfo() throws Exception {
        String query = "accountType=UNIFIED";

        JSONObject response = BybitApiClient.sendSignedGet(WALLET_BALANCE, query);
        JSONArray positions = response.optJSONObject("result").optJSONArray("list");
        if (positions != null && !positions.isEmpty()) {
            JSONObject pos = positions.getJSONObject(0);
            double totalMarginBalance = pos.optDouble("totalMarginBalance", 0.0);

            return totalMarginBalance;
        }

        return 0;
    }
}