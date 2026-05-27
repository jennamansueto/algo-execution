package com.sellside.algo.orders;

import com.sellside.algo.model.Instrument;
import com.sellside.algo.model.Side;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Client-level order representing the full execution mandate.
 * Contains the target parameters and tracks aggregate progress.
 */
public class ParentOrder {

    public enum ParentOrderStatus {
        EXECUTING,
        CANCELLING,
        CANCELLING_FOR_MODIFY,
        COMPLETED,
        CANCELLED
    }

    private final String orderId;
    private final String clientId;
    private final Instrument instrument;
    private final Side side;
    private long targetQuantity;
    private final Duration horizon;
    private final Duration interval;
    private final double participationCap;
    private final long startTimeNanos;

    private final List<ChildOrder> children;
    private ParentOrderStatus status;

    public ParentOrder(String orderId, String clientId, Instrument instrument, Side side,
                       long targetQuantity, Duration horizon, Duration interval,
                       double participationCap, long startTimeNanos) {
        this.orderId = orderId;
        this.clientId = clientId;
        this.instrument = instrument;
        this.side = side;
        this.targetQuantity = targetQuantity;
        this.horizon = horizon;
        this.interval = interval;
        this.participationCap = participationCap;
        this.startTimeNanos = startTimeNanos;
        this.children = new ArrayList<>();
        this.status = ParentOrderStatus.EXECUTING;
    }

    public void updateTarget(long newTarget) {
        this.targetQuantity = newTarget;
    }

    public void addChild(ChildOrder child) {
        children.add(child);
    }

    public List<ChildOrder> getOutstandingChildren() {
        return children.stream()
                .filter(ChildOrder::isOutstanding)
                .toList();
    }

    public List<ChildOrder> getChildrenInState(OrderStatus status) {
        return children.stream()
                .filter(c -> c.getStatus() == status)
                .toList();
    }

    public List<ChildOrder> getPendingCancelChildren() {
        return children.stream()
                .filter(c -> c.getStatus() == OrderStatus.PENDING_CANCEL)
                .toList();
    }

    public ChildOrder findChild(String orderId) {
        return children.stream()
                .filter(c -> c.getOrderId().equals(orderId))
                .findFirst()
                .orElse(null);
    }

    public String getOrderId() {
        return orderId;
    }

    public String getClientId() {
        return clientId;
    }

    public Instrument getInstrument() {
        return instrument;
    }

    public Side getSide() {
        return side;
    }

    public long getTargetQuantity() {
        return targetQuantity;
    }

    public Duration getHorizon() {
        return horizon;
    }

    public Duration getInterval() {
        return interval;
    }

    public double getParticipationCap() {
        return participationCap;
    }

    public long getStartTimeNanos() {
        return startTimeNanos;
    }

    public List<ChildOrder> getChildren() {
        return Collections.unmodifiableList(children);
    }

    public ParentOrderStatus getStatus() {
        return status;
    }

    public void setStatus(ParentOrderStatus status) {
        this.status = status;
    }

    public long getEndTimeNanos() {
        return startTimeNanos + horizon.toNanos();
    }

    @Override
    public String toString() {
        return String.format("ParentOrder{id=%s, client=%s, %s %s %d, status=%s}",
                orderId, clientId, side, instrument.getSymbol(), targetQuantity, status);
    }
}
