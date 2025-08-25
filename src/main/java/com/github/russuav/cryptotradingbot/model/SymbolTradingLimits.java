package com.github.russuav.cryptotradingbot.model;

import lombok.Getter;

@Getter
public class SymbolTradingLimits {
    public final String symbol;
    public final double maxQty;
    public final double qtyStep;
    public final double tickSize;

    public SymbolTradingLimits(String symbol, double maxQty, double qtyStep, double tickSize) {
        this.symbol = symbol;
        this.maxQty = maxQty;
        this.qtyStep = qtyStep;
        this.tickSize = tickSize;
    }
}