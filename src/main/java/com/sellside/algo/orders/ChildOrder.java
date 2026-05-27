package com.sellside.algo.orders;

import com.sellside.algo.model.Instrument;
import com.sellside.algo.model.Side;
import com.sellside.algo.model.Venue;

/**
 * Represents a single order sent to a venue. Managed by the execution engine.
 * Each parent order spawns multiple child orders across venues over time.
 */
public class ChildOrder {

    private final String orderId;
    private final String parentOrderId;
    private final Instrument instrument;
    private final Side side;
    private final long quantity;
    private final double limitPrice;
    private final Venue venue;
    private final long submittedAtNanos;

    private final OrderStateMachine stateMachine;
    private long filledQuantity;
    private double avgFillPrice;
    private long lastFillTimeNanos;

    public ChildOrder(String orderId, String parentOrderId, Instrument instrument,
                      Side side, long quantity, double limitPrice, Venue venue,
                      long submittedAtNanos) {
        this.orderId = orderId;
        this.parentOrderId = parentOrderId;
        this.instrument = instrument;
        this.side = side;
        this.quantity = quantity;
        this.limitPrice = limitPrice;
        this.venue = venue;
        this.submittedAtNanos = submittedAtNanos;
        this.stateMachine = new OrderStateMachine();
        this.filledQuantity = 0;
        this.avgFillPrice = 0.0;
        this.lastFillTimeNanos = 0;
    }

    public ChildOrder(String orderId, String parentOrderId, Instrument instrument,
                      Side side, long quantity, double limitPrice, Venue venue,
                      long submittedAtNanos, OrderStatus initialStatus, long initialFilled) {
        this.orderId = orderId;
        this.parentOrderId = parentOrderId;
        this.instrument = instrument;
        this.side = side;
        this.quantity = quantity;
        this.limitPrice = limitPrice;
        this.venue = venue;
        this.submittedAtNanos = submittedAtNanos;
        this.stateMachine = new OrderStateMachine(initialStatus);
        this.filledQuantity = initialFilled;
        this.avgFillPrice = limitPrice;
        this.lastFillTimeNanos = 0;
    }

    public long remainingQuantity() {
        return quantity - filledQuantity;
    }

    public void applyFill(long qty, double price, long timeNanos) {
        double totalValue = (avgFillPrice * filledQuantity) + (price * qty);
        filledQuantity += qty;
        avgFillPrice = filledQuantity > 0 ? totalValue / filledQuantity : 0.0;
        lastFillTimeNanos = timeNanos;

        if (filledQuantity >= quantity) {
            stateMachine.transition(OrderStatus.FILLED);
        } else {
            if (stateMachine.getCurrentStatus() != OrderStatus.PARTIALLY_FILLED) {
                stateMachine.transition(OrderStatus.PARTIALLY_FILLED);
            }
        }
    }

    /**
     * Records a fill on an order already in terminal CANCELED state.
     * Used when a venue fill arrives after a cancel-ack due to network
     * reordering. Updates fill tracking without attempting a state transition.
     */
    public void applyLateFill(long qty, double price, long timeNanos) {
        double totalValue = (avgFillPrice * filledQuantity) + (price * qty);
        filledQuantity += qty;
        avgFillPrice = filledQuantity > 0 ? totalValue / filledQuantity : 0.0;
        lastFillTimeNanos = timeNanos;
    }

    public void applyCancelAck(long timeNanos) {
        stateMachine.transition(OrderStatus.CANCELED);
        this.lastFillTimeNanos = timeNanos;
    }

    public void applyReject(long timeNanos) {
        stateMachine.transition(OrderStatus.REJECTED);
    }

    public void markSubmitted() {
        stateMachine.transition(OrderStatus.SUBMITTED);
    }

    public void markAccepted() {
        stateMachine.transition(OrderStatus.ACCEPTED);
    }

    public void markPendingCancel() {
        stateMachine.transition(OrderStatus.PENDING_CANCEL);
    }

    public void markPendingModify() {
        stateMachine.transition(OrderStatus.PENDING_MODIFY);
    }

    public OrderStatus getStatus() {
        return stateMachine.getCurrentStatus();
    }

    public boolean isTerminal() {
        return stateMachine.isTerminal();
    }

    public boolean isOutstanding() {
        OrderStatus status = getStatus();
        return status == OrderStatus.ACCEPTED || status == OrderStatus.PARTIALLY_FILLED;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getParentOrderId() {
        return parentOrderId;
    }

    public Instrument getInstrument() {
        return instrument;
    }

    public Side getSide() {
        return side;
    }

    public long getQuantity() {
        return quantity;
    }

    public double getLimitPrice() {
        return limitPrice;
    }

    public Venue getVenue() {
        return venue;
    }

    public long getSubmittedAtNanos() {
        return submittedAtNanos;
    }

    public long getFilledQuantity() {
        return filledQuantity;
    }

    public double getAvgFillPrice() {
        return avgFillPrice;
    }

    public long getLastFillTimeNanos() {
        return lastFillTimeNanos;
    }

    public OrderStateMachine getStateMachine() {
        return stateMachine;
    }

    @Override
    public String toString() {
        return String.format("ChildOrder{id=%s, venue=%s, qty=%d, filled=%d, status=%s}",
                orderId, venue.getId(), quantity, filledQuantity, getStatus());
    }
}
