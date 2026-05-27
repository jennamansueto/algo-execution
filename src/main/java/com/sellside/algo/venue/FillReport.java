package com.sellside.algo.venue;

public class FillReport {

    private final String orderId;
    private final String venueId;
    private final long fillQuantity;
    private final double fillPrice;
    private final long cumulativeQuantity;
    private final long fillTimeNanos;
    private final boolean isFinal;

    public FillReport(String orderId, String venueId, long fillQuantity, double fillPrice,
                      long cumulativeQuantity, long fillTimeNanos, boolean isFinal) {
        this.orderId = orderId;
        this.venueId = venueId;
        this.fillQuantity = fillQuantity;
        this.fillPrice = fillPrice;
        this.cumulativeQuantity = cumulativeQuantity;
        this.fillTimeNanos = fillTimeNanos;
        this.isFinal = isFinal;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getVenueId() {
        return venueId;
    }

    public long getFillQuantity() {
        return fillQuantity;
    }

    public double getFillPrice() {
        return fillPrice;
    }

    public long getCumulativeQuantity() {
        return cumulativeQuantity;
    }

    public long getFillTimeNanos() {
        return fillTimeNanos;
    }

    public boolean isFinal() {
        return isFinal;
    }

    @Override
    public String toString() {
        return String.format("FillReport{order=%s, venue=%s, qty=%d, price=%.5f, cumQty=%d}",
                orderId, venueId, fillQuantity, fillPrice, cumulativeQuantity);
    }
}
