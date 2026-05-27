package com.sellside.algo.model;

public class Instrument {

    private final String symbol;
    private final AssetClass assetClass;
    private final int lotSize;
    private final double tickSize;

    public Instrument(String symbol, AssetClass assetClass, int lotSize, double tickSize) {
        this.symbol = symbol;
        this.assetClass = assetClass;
        this.lotSize = lotSize;
        this.tickSize = tickSize;
    }

    public String getSymbol() {
        return symbol;
    }

    public AssetClass getAssetClass() {
        return assetClass;
    }

    public int getLotSize() {
        return lotSize;
    }

    public double getTickSize() {
        return tickSize;
    }

    @Override
    public String toString() {
        return symbol + " [" + assetClass + "]";
    }
}
