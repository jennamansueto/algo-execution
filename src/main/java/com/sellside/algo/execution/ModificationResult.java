package com.sellside.algo.execution;

public class ModificationResult {

    public enum Status {
        PENDING,
        ACCEPTED,
        REJECTED
    }

    private final Status status;
    private final String reason;
    private final long currentPosition;
    private final long newTarget;

    private ModificationResult(Status status, String reason, long currentPosition, long newTarget) {
        this.status = status;
        this.reason = reason;
        this.currentPosition = currentPosition;
        this.newTarget = newTarget;
    }

    public static ModificationResult pending() {
        return new ModificationResult(Status.PENDING, null, 0, 0);
    }

    public static ModificationResult accepted(long currentPosition, long newTarget) {
        return new ModificationResult(Status.ACCEPTED, null, currentPosition, newTarget);
    }

    public static ModificationResult rejected(String reason, long currentPosition, long newTarget) {
        return new ModificationResult(Status.REJECTED, reason, currentPosition, newTarget);
    }

    public Status getStatus() {
        return status;
    }

    public String getReason() {
        return reason;
    }

    public long getCurrentPosition() {
        return currentPosition;
    }

    public long getNewTarget() {
        return newTarget;
    }

    public boolean isPending() {
        return status == Status.PENDING;
    }

    public boolean isAccepted() {
        return status == Status.ACCEPTED;
    }

    public boolean isRejected() {
        return status == Status.REJECTED;
    }
}
