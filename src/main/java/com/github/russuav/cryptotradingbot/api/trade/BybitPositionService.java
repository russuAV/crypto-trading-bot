package com.github.russuav.cryptotradingbot.api.trade;

import com.github.russuav.cryptotradingbot.api.client.BybitApiClient;
import com.github.russuav.cryptotradingbot.api.info.BybitLimitsService;
import com.github.russuav.cryptotradingbot.config.EnvConfig;
import com.github.russuav.cryptotradingbot.model.Position;
import com.github.russuav.cryptotradingbot.model.SymbolTradingLimits;
import com.github.russuav.cryptotradingbot.telegram.TelegramNotifier;
import com.github.russuav.cryptotradingbot.service.MarketService;
import com.github.russuav.cryptotradingbot.api.info.BybitPositionInfoService;
import com.github.russuav.cryptotradingbot.util.TradeUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.json.JSONObject;
import org.springframework.stereotype.Service;

import java.util.Locale;


@Slf4j
@RequiredArgsConstructor
@Service
public class BybitPositionService {
    private static final String SET_STOP_URL = EnvConfig.SET_STOP_URL;

    private final BybitPositionInfoService bybitPositionInfoService;
    private final BybitLimitsService bybitLimitsService;
    private final TelegramNotifier notifier;

    public void setStopLoss(String symbol, double stopLoss,
                            boolean isLong) throws Exception {
        // Сколько раз пробуем
        final int MAX_RETRIES = 3;

        SymbolTradingLimits limits = bybitLimitsService.getLimitsWithRetries(symbol, MAX_RETRIES);
        if (limits == null) {
            log.warn("Не удалось получить лимиты для {}, пропускаю установку SL", symbol);
            return;
        }

        double tickSize = limits.getTickSize();

        // 2) Базовый шаг подвижки: 0.1% от цены, но не меньше 1 тик
        double baseStep = Math.max(Math.abs(stopLoss) * 0.001, tickSize);

        // 3) Нормализуем стартовый SL к тик-сайзу
        double currentSl = TradeUtils.normalizeToTick(stopLoss, tickSize);

        JSONObject lastResponse = null;

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            JSONObject stopBody = createBaseOrderPositionPayload(symbol);
            stopBody.put("stopLoss", String.format(Locale.US, "%.7f", currentSl));
            stopBody.put("slTriggerBy", "LastPrice");

            JSONObject orderResponse = BybitApiClient.sendSignedPost(SET_STOP_URL, stopBody);
            lastResponse = orderResponse;

            String retCode = orderResponse.optString("retCode");
            String retMsg = orderResponse.optString("retMsg");

            if ("0".equals(retCode)) {
                log.info("✅ Стоп-лосс установлен для {} = {}", symbol, currentSl);
                return;
            }

            boolean priceInvalid = false;
            String msg = retMsg != null ? retMsg.toLowerCase() : "";

            if (msg.contains("should lower than")) {
                if (isLong) priceInvalid = true;
            } else if (msg.contains("should greater")) {
                if (!isLong) priceInvalid = true;
            } else if (retCode.equals("10001")) {
                priceInvalid = true;
            }

            if (!priceInvalid) {
                // Это не ценовая ошибка — нет смысла крутить SL дальше
                log.error("❌ Не удалось выставить SL для {}: {}", symbol, orderResponse);
                return;
            }

            // 5) Двигаем цену в правильную сторону и нормализуем к тик-сайзу
            if (isLong) {
                currentSl = TradeUtils.normalizeToTick(currentSl - baseStep, tickSize);
            } else {
                currentSl = TradeUtils.normalizeToTick(currentSl + baseStep, tickSize);
            }

            // Немного увеличиваем шаг при следующих попытках (экспоненциально/линейно)
            baseStep *= 1.5;

            Thread.sleep(200L * attempt);
        }

        log.error("❌ Не удалось установить стоп-лосс для {} после {} попыток. {}", symbol, MAX_RETRIES, lastResponse);
        notifier.sendMessage("🚨 Не удалось установить стоп-лосс для " + symbol + " после " +
                MAX_RETRIES + " попыток. Проверь позицию вручную. Ответ байбит: " + lastResponse);
    }

    public void setTakeProfit(String symbol, double takeProfit) throws Exception {
        JSONObject stopBody = createBaseOrderPositionPayload(symbol);
        stopBody.put("takeProfit", String.format(Locale.US, "%.7f", takeProfit));
        stopBody.put("tpTriggerBy", "MarkPrice");

        JSONObject orderResponse = BybitApiClient.sendSignedPost(SET_STOP_URL, stopBody);
        if (!"0".equals(orderResponse.optString("retCode"))) {
            log.info("⚠️ Не удалось выставить тейк-профит: " + orderResponse);
        } else {
            log.info("✅Тейк-профит установлен для {}", symbol);
        }
    }

    public boolean setTrailingStop(String symbol, double trailingDistance, double activationPrice,
                                   MarketService marketService, TelegramNotifier notifier) throws Exception {
        final int MAX_RETRIES = 3;
        final double PRICE_INCREMENT = 0.001; // 0.1% для коррекции цены активации

        for (int attempt = 1; attempt <= MAX_RETRIES; attempt++) {
            JSONObject stopBody = createBaseOrderPositionPayload(symbol);
            stopBody.put("trailingStop", String.format(Locale.US, "%.7f", trailingDistance));
            stopBody.put("activePrice", String.format(Locale.US, "%.7f", activationPrice));

            JSONObject response = BybitApiClient.sendSignedPost(SET_STOP_URL, stopBody);
            String retCode = response.optString("retCode");
            if ("0".equals(retCode)) {
                String msg = String.format(
                        "✅ Трейлинг-стоп установлен для %s\n" +
                                "• Расстояние: %.5f\n" +
                                "• Цена активации: %.5f",
                        symbol, trailingDistance, activationPrice);
                log.info(msg);
//                notifier.sendMessage(msg);

                return true;
            } else if ("10001".equals(retCode)) { // Price/Wrong trigger price
                // Корректируем цену активации
                Position position = bybitPositionInfoService.getPositionInfo(symbol);
                if (position != null && position.isOpen) {
                    double currentPrice = marketService.getLastPrice(symbol);
                    activationPrice = position.side.equalsIgnoreCase("Buy")
                            ? currentPrice * (1 + PRICE_INCREMENT * attempt)
                            : currentPrice * (1 - PRICE_INCREMENT * attempt);
                    log.warn("⚠️ Попытка {}: корректируем цену активации до {}", attempt, activationPrice);
                    Thread.sleep(200);
                }
            } else {
                log.error("❌ Ошибка установки трейлинга: {}", response);
//                notifier.sendMessage("❌ Ошибка установки трейлинга для " + symbol +
//                        ": " + response.optString("retMsg", "Unknown error"));

                return false;
            }
        }

        log.error("❌ Не удалось установить трейлинг-стоп для {} после {} попыток", symbol, MAX_RETRIES);
//        notifier.sendMessage("❌ Не удалось установить трейлинг для " + symbol + " после " + MAX_RETRIES + " попыток");

        return false;
    }

    private JSONObject createBaseOrderPositionPayload(String symbol) {
        JSONObject body = new JSONObject();
        body.put("category", "linear");
        body.put("symbol", symbol);
        body.put("tpslMode", "Full");
        body.put("positionIdx", "0");
        body.put("timestamp", String.valueOf(System.currentTimeMillis()));

        return body;
    }
}