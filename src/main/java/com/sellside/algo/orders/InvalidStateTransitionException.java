package com.sellside.algo.orders;

public class InvalidStateTransitionException extends RuntimeException {

    private final OrderStatus fromStatus;
    private final OrderStatus toStatus;

    public InvalidStateTransitionException(OrderStatus fromStatus, OrderStatus toStatus) {
        super(String.format("Invalid state transition: %s -> %s", fromStatus, toStatus));
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
    }

    public OrderStatus getFromStatus() {
        return fromStatus;
    }

    public OrderStatus getToStatus() {
        return toStatus;
    }
}
