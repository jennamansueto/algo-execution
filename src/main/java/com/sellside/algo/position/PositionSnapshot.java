package com.sellside.algo.position;

import java.util.Collections;
import java.util.Map;

public class PositionSnapshot {

    private final long totalFilled;
    private final long targetQuantity;
    private final long remaining;
    private final Map<String, Long> filledPerVenue;
    private final Map<String, Long> filledPerChild;
    private final double vwap;
    private final boolean overTraded;

    public PositionSnapshot(long totalFilled, long targetQuantity, Map<String, Long> filledPerVenue,
                            Map<String, Long> filledPerChild, double vwap) {
        this.totalFilled = totalFilled;
        this.targetQuantity = targetQuantity;
        this.remaining = targetQuantity - totalFilled;
        this.filledPerVenue = Collections.unmodifiableMap(filledPerVenue);
        this.filledPerChild = Collections.unmodifiableMap(filledPerChild);
        this.vwap = vwap;
        this.overTraded = totalFilled > targetQuantity;
    }

    public long getTotalFilled() {
        return totalFilled;
    }

    public long getTargetQuantity() {
        return targetQuantity;
    }

    public long getRemaining() {
        return remaining;
    }

    public Map<String, Long> getFilledPerVenue() {
        return filledPerVenue;
    }

    public Map<String, Long> getFilledPerChild() {
        return filledPerChild;
    }

    public double getVwap() {
        return vwap;
    }

    public boolean isOverTraded() {
        return overTraded;
    }

    public boolean isComplete() {
        return totalFilled >= targetQuantity;
    }
}
