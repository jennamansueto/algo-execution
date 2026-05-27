package com.sellside.algo.model;

public class Price {

    private final double bid;
    private final double ask;
    private final double mid;
    private final double spread;
    private final long volumePerMin;

    public Price(double bid, double ask, long volumePerMin) {
        this.bid = bid;
        this.ask = ask;
        this.mid = (bid + ask) / 2.0;
        this.spread = ask - bid;
        this.volumePerMin = volumePerMin;
    }

    public static Price fromMidAndSpread(double mid, double spread, long volumePerMin) {
        double halfSpread = spread / 2.0;
        return new Price(mid - halfSpread, mid + halfSpread, volumePerMin);
    }

    public double getBid() {
        return bid;
    }

    public double getAsk() {
        return ask;
    }

    public double getMid() {
        return mid;
    }

    public double getSpread() {
        return spread;
    }

    public long getVolumePerMin() {
        return volumePerMin;
    }

    @Override
    public String toString() {
        return String.format("%.5f/%.5f (vol=%d/min)", bid, ask, volumePerMin);
    }
}
