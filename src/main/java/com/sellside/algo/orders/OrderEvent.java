package com.sellside.algo.orders;

public class OrderEvent {

    private final String orderId;
    private final OrderStatus previousStatus;
    private final OrderStatus newStatus;
    private final long timestampNanos;
    private final String description;

    public OrderEvent(String orderId, OrderStatus previousStatus, OrderStatus newStatus,
                      long timestampNanos, String description) {
        this.orderId = orderId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.timestampNanos = timestampNanos;
        this.description = description;
    }

    public String getOrderId() {
        return orderId;
    }

    public OrderStatus getPreviousStatus() {
        return previousStatus;
    }

    public OrderStatus getNewStatus() {
        return newStatus;
    }

    public long getTimestampNanos() {
        return timestampNanos;
    }

    public String getDescription() {
        return description;
    }

    @Override
    public String toString() {
        return String.format("OrderEvent{order=%s, %s->%s, t=%d}", orderId, previousStatus, newStatus, timestampNanos);
    }
}
