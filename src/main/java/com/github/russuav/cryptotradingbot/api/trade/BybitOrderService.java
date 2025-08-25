package com.github.russuav.cryptotradingbot.api.trade;

import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;
import com.github.russuav.cryptotradingbot.config.BotStrategyConfig;
import com.github.russuav.cryptotradingbot.config.EnvConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Slf4j
@RequiredArgsConstructor
@Service
public class BybitOrderService {
    private static final String MAKE_ORDER_URL = EnvConfig.MAKE_ORDER_URL;

    public boolean placeMarketOrder(String symbol,
                                    String side,
                                    String qty,
                                    double atr,
                                    double lastPrice) throws Exception {

        try {
            boolean isLong = side.equals("Buy");
            double stopLoss = isLong ? lastPrice - atr * 2 : lastPrice + atr * 2;
            double takeProfit = isLong ? lastPrice + atr : lastPrice - atr;

            JSONObject body = createBaseOrderPayload(symbol, side, qty);
            body.put("stopLoss", String.format(Locale.US, "%.7f", stopLoss));
            body.put("slTriggerBy", "LastPrice");

            if (BotStrategyConfig.USE_INLINE_TP) {
                body.put("takeProfit", String.format(Locale.US, "%.7f", takeProfit));
                body.put("tpTriggerBy", "LastPrice");
            }

            JSONObject orderResponse = BybitApiClient.sendSignedPost(MAKE_ORDER_URL, body);
            if (!"0".equals(orderResponse.optString("retCode"))) {
                log.warn("❌ Ошибка при создании ордера по {}: {}", symbol, orderResponse);
                return false;
            }

            JSONObject result = orderResponse.optJSONObject("result");
            if (result != null && result.has("orderId")) {
                String orderId = result.getString("orderId");
                log.info("✅ Сделка по {} открыта! orderId: {}", symbol, orderId);
                return true;
            }

            log.warn("⚠️ Не удалось получить orderId из ответа: {}", orderResponse);
            return false;
        } catch (Exception e) {
            log.error("❌ Исключение при создании ордера по {}: {}", symbol, e.getMessage(), e);
            return false;
        }
    }

    public boolean cancelOrder(String symbol,
                                      String side,
                                      String qty) throws Exception {
        try {
            JSONObject body = createBaseOrderPayload(symbol, side, qty);

            JSONObject orderResponse = BybitApiClient.sendSignedPost(MAKE_ORDER_URL, body);
            if (!"0".equals(orderResponse.optString("retCode"))) {
                log.warn("❌ Ошибка при закрытии ордера по {}: {}", symbol, orderResponse);
                return false;
            }

            JSONObject result = orderResponse.optJSONObject("result");
            if (result != null && result.has("orderId")) {
                String orderId = result.getString("orderId");
                log.info("🔄 Сделка по {} закрыта! orderId: {}", symbol, orderId);
                return true;
            }

            log.warn("⚠️ Не удалось получить orderId из ответа: {}", orderResponse);
            return false;
        } catch (Exception e) {
            log.error("❌ Исключение при закрытии ордера: {}", e.getMessage(), e);
            return false;
        }
    }

    private JSONObject createBaseOrderPayload(String symbol, String side, String qty) {
        JSONObject body = new JSONObject();
        body.put("category", "linear");
        body.put("symbol", symbol);
        body.put("side", side);
        body.put("orderType", "Market");
        body.put("qty", qty);
        body.put("timeInForce", "GoodTillCancel");
        body.put("positionIdx", "0");
        return body;
    }
}