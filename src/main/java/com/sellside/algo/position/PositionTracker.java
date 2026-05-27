package com.sellside.algo.position;

import com.sellside.algo.orders.ChildOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Map;

/**
 * Tracks aggregate execution progress across all child orders and venues.
 *
 * Invariant: totalFilled must always equal sum of all child order filledQuantity
 * for children in FILLED or PARTIALLY_FILLED state.
 *
 * Invariant: totalFilled must never exceed parentOrder.targetQuantity
 * (violation = over-trade, requires immediate alerting)
 */
public class PositionTracker {

    private static final Logger log = LoggerFactory.getLogger(PositionTracker.class);

    private final Map<String, Long> filledPerVenue;
    private final Map<String, Long> filledPerChild;
    private long totalFilled;
    private long targetQuantity;
    private double totalCostBasis;
    private boolean overTradeDetected;

    public PositionTracker(long targetQuantity) {
        this.filledPerVenue = new HashMap<>();
        this.filledPerChild = new HashMap<>();
        this.totalFilled = 0;
        this.targetQuantity = targetQuantity;
        this.totalCostBasis = 0.0;
        this.overTradeDetected = false;
    }

    public PositionTracker(long targetQuantity, long initialFilled) {
        this(targetQuantity);
        this.totalFilled = initialFilled;
    }

    public PositionTracker(long targetQuantity, long initialFilled, double initialCostBasis) {
        this(targetQuantity);
        this.totalFilled = initialFilled;
        this.totalCostBasis = initialCostBasis;
    }

    public void recordFill(ChildOrder order, long quantity, double price) {
        String venueId = order.getVenue().getId();
        String childId = order.getOrderId();

        filledPerVenue.merge(venueId, quantity, Long::sum);
        filledPerChild.merge(childId, quantity, Long::sum);
        totalFilled += quantity;
        totalCostBasis += quantity * price;

        if (totalFilled > targetQuantity) {
            overTradeDetected = true;
            log.warn("OVER-TRADE DETECTED: filled={} exceeds target={}, excess={}",
                    totalFilled, targetQuantity, totalFilled - targetQuantity);
        }
    }

    public long getTotalFilled() {
        return totalFilled;
    }

    public long getRemaining() {
        return targetQuantity - totalFilled;
    }

    public boolean isOverTraded() {
        return overTradeDetected;
    }

    public boolean isComplete() {
        return totalFilled >= targetQuantity;
    }

    public PositionSnapshot snapshot() {
        return new PositionSnapshot(
                totalFilled,
                targetQuantity,
                new HashMap<>(filledPerVenue),
                new HashMap<>(filledPerChild),
                getVwap()
        );
    }

    public void updateTarget(long newTarget) {
        this.targetQuantity = newTarget;
        if (totalFilled > targetQuantity) {
            overTradeDetected = true;
        }
    }

    public Map<String, Long> getPerVenueBreakdown() {
        return new HashMap<>(filledPerVenue);
    }

    public double getVwap() {
        if (totalFilled == 0) return 0.0;
        return totalCostBasis / totalFilled;
    }

    public long getTargetQuantity() {
        return targetQuantity;
    }
}
