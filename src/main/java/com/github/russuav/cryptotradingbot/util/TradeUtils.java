package com.github.russuav.cryptotradingbot.util;

import java.util.Locale;

public class TradeUtils {

    // Форматирует количество с учётом точности шага qtyStep (например, 0.01 → 2 знака после запятой).
    public static int countDecimals(double step) {
        String stepStr = String.valueOf(step);
        if (stepStr.contains(".")) {
            return stepStr.length() - stepStr.indexOf('.') - 1;
        }
        return 0;
    }

    // Определяет количество знаков после запятой на основе шага qtyStep.
    public static String formatQty(double qty, double step) {
        return String.format(Locale.US, "%." + countDecimals(step) + "f", qty);
    }

    public static double calculateQty(double amount, double price, double step, double maxQty) {
        double rawQty = amount / price;
        double qty = Math.floor(rawQty / step) * step;
        return Math.min(qty, maxQty);
    }

    public static double normalizeToTick(double price, double tick) {
        return Math.floor(price / tick) * tick;
    }
}