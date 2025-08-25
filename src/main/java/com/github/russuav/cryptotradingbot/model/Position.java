package com.github.russuav.cryptotradingbot.model;

import lombok.Data;

@Data
public class Position {
    public String symbol;
    public boolean isOpen;
    public double size;
    public double avgPrice;
    public double stopLoss;
    public double takeProfit;
    public double trailingStop;
    public String side;

    public Position(String symbol, boolean isOpen, double size, double avgPrice,
                    double stopLoss, double takeProfit, double trailingStop, String side) {
        this.symbol = symbol;
        this.isOpen = isOpen;
        this.size = size;
        this.avgPrice = avgPrice;
        this.stopLoss = stopLoss;
        this.takeProfit = takeProfit;
        this.trailingStop = trailingStop;
        this.side = side;
    }
}