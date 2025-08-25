package com.github.russuav.cryptotradingbot.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TradeUtilsTest {

    @Test
    void formatQty_respectsStepPrecision() {
        // step = 0.01 → 2 знака
        assertEquals("1.23", TradeUtils.formatQty(1.2349, 0.01));
        assertEquals("0.00", TradeUtils.formatQty(0.0, 0.01));
        // step = 0.001 → 3 знака
        assertEquals("2.345", TradeUtils.formatQty(2.3454, 0.001));
    }

    @Test
    void calculateQty_floorsToStep_andCapsByMax() {
        // amount=100$, price=3.33$, step=0.01 → raw=30.030030... → floor к 30.03
        double qty = TradeUtils.calculateQty(100.0, 3.33, 0.01, 1_000);
        assertEquals(30.03, qty, 1e-9);

        // ограничение по maxQty
        double capped = TradeUtils.calculateQty(1000.0, 0.5, 0.1, 50.0);
        // raw=2000, floor к шагу 0.1 = 2000.0 → cap до 50.0
        assertEquals(50.0, capped, 1e-9);

        // шаг 0.001
        double qty3 = TradeUtils.calculateQty(10.0, 1.2345, 0.001, 1000.0);
        // raw ≈ 8.100... → floor до 8.1 кратно 0.001 = 8.100
        assertEquals(8.1, qty3, 1e-9);
    }

    @Test
    void normalizeToTick_floorsDownToNearestTick() {
        assertEquals(1.23, TradeUtils.normalizeToTick(1.2399, 0.01), 1e-9);
        assertEquals(1.20, TradeUtils.normalizeToTick(1.209, 0.01), 1e-9);
        // когда уже на тике — без изменений
        assertEquals(1.25, TradeUtils.normalizeToTick(1.25, 0.05), 1e-9);
        // крупный тик
        assertEquals(100.0, TradeUtils.normalizeToTick(104.9, 5.0), 1e-9);
    }
}
