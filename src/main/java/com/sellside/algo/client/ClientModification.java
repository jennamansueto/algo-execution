package com.sellside.algo.client;

public class ClientModification {

    private final String parentOrderId;
    private final String clientId;
    private final long newTargetQuantity;
    private final String reason;
    private final long requestedAtNanos;

    public ClientModification(String parentOrderId, String clientId, long newTargetQuantity,
                              String reason, long requestedAtNanos) {
        this.parentOrderId = parentOrderId;
        this.clientId = clientId;
        this.newTargetQuantity = newTargetQuantity;
        this.reason = reason;
        this.requestedAtNanos = requestedAtNanos;
    }

    public String getParentOrderId() {
        return parentOrderId;
    }

    public String getClientId() {
        return clientId;
    }

    public long getNewTargetQuantity() {
        return newTargetQuantity;
    }

    public String getReason() {
        return reason;
    }

    public long getRequestedAtNanos() {
        return requestedAtNanos;
    }

    @Override
    public String toString() {
        return String.format("ClientModification{parent=%s, newTarget=%d, reason='%s'}",
                parentOrderId, newTargetQuantity, reason);
    }
}
