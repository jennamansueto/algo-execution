package com.sellside.algo.client;

public class ClientInstruction {

    private final String parentOrderId;
    private final String clientId;
    private final String instructionType;
    private final String reason;
    private final long requestedAtNanos;

    public ClientInstruction(String parentOrderId, String clientId, String instructionType,
                             String reason, long requestedAtNanos) {
        this.parentOrderId = parentOrderId;
        this.clientId = clientId;
        this.instructionType = instructionType;
        this.reason = reason;
        this.requestedAtNanos = requestedAtNanos;
    }

    public String getParentOrderId() {
        return parentOrderId;
    }

    public String getClientId() {
        return clientId;
    }

    public String getInstructionType() {
        return instructionType;
    }

    public String getReason() {
        return reason;
    }

    public long getRequestedAtNanos() {
        return requestedAtNanos;
    }
}
