package com.github.russuav.cryptotradingbot.model;

public class PositionTracker {
    public double entryPrice;
    public double atr;
    public boolean isLong;
    public double bestPrice; // Лучшая достигнутая цена
    public boolean trailingActivated = false;
    public double currentStop; // Текущее значение стопа

    public PositionTracker(double entryPrice, double atr, boolean isLong) {
        this.entryPrice = entryPrice;
        this.atr = atr;
        this.isLong = isLong;
        this.bestPrice = entryPrice;
        // Начальный стоп-лосс (2 ATR от входа)
        this.currentStop = isLong
                ? entryPrice - atr * 2
                : entryPrice + atr * 2;
    }

    public void update(double currentPrice) {
        // Обновляем лучшую цену
        if (isLong) {
            bestPrice = Math.max(bestPrice, currentPrice);
        } else {
            bestPrice = Math.min(bestPrice, currentPrice);
        }

        // Активация трейлинга при достижении 1 ATR прибыли
        if (!trailingActivated) {
            double activationLevel = isLong
                    ? entryPrice + atr * 1.0
                    : entryPrice - atr * 1.0;

            if ((isLong && currentPrice >= activationLevel) ||
                    (!isLong && currentPrice <= activationLevel)) {
                trailingActivated = true;
            }
        }

        // Обновление стопа если трейлинг активирован
        if (trailingActivated) {
            double newStop = isLong
                    ? bestPrice - atr * 1.5
                    : bestPrice + atr * 1.5;

            // Для лонга: стоп только повышается, для шорта - только понижается
            if ((isLong && newStop > currentStop) ||
                    (!isLong && newStop < currentStop)) {
                currentStop = newStop;
            }
        }
    }
}