package com.sellside.algo.orders;

public enum OrderStatus {
    INITIALIZED,
    SUBMITTED,
    ACCEPTED,
    PARTIALLY_FILLED,
    FILLED,
    PENDING_CANCEL,
    PENDING_MODIFY,
    CANCELED,
    REJECTED,
    EXPIRED;

    public boolean isTerminal() {
        return this == FILLED || this == CANCELED || this == REJECTED || this == EXPIRED;
    }

    public boolean isInFlight() {
        return this == PENDING_CANCEL || this == PENDING_MODIFY;
    }
}
