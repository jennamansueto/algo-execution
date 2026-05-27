package com.sellside.algo.execution;

import com.sellside.algo.client.ClientModification;
import com.sellside.algo.client.ModificationRejection;
import com.sellside.algo.core.*;
import com.sellside.algo.model.Price;
import com.sellside.algo.orders.ChildOrder;
import com.sellside.algo.orders.OrderStatus;
import com.sellside.algo.orders.ParentOrder;
import com.sellside.algo.position.PositionTracker;
import com.sellside.algo.venue.VenueGateway;
import com.sellside.algo.venue.VenueResponse;
import com.sellside.algo.venue.VenueRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Top-level orchestrator. Wires together the strategy, modification handler,
 * position tracker, and venue gateway. Processes events from the event loop.
 */
public class ExecutionEngine implements EventListener {

    private static final Logger log = LoggerFactory.getLogger(ExecutionEngine.class);

    private final EventLoop eventLoop;
    private final VirtualClock clock;
    private final TwapStrategy strategy;
    private final ModificationHandler modificationHandler;
    private final PositionTracker positionTracker;
    private final VenueRouter venueRouter;
    private final ParentOrder parentOrder;

    private final List<ChildOrder> recentlySubmitted;
    private final List<ModificationRejection> rejections;
    private boolean retrySubmitted;
    private int cancelRequestsSent;

    public ExecutionEngine(EventLoop eventLoop, VirtualClock clock, TwapStrategy strategy,
                           ModificationHandler modificationHandler, PositionTracker positionTracker,
                           VenueRouter venueRouter, ParentOrder parentOrder) {
        this.eventLoop = eventLoop;
        this.clock = clock;
        this.strategy = strategy;
        this.modificationHandler = modificationHandler;
        this.positionTracker = positionTracker;
        this.venueRouter = venueRouter;
        this.parentOrder = parentOrder;
        this.recentlySubmitted = new ArrayList<>();
        this.rejections = new ArrayList<>();
        this.retrySubmitted = false;
        this.cancelRequestsSent = 0;

        strategy.setEngine(this);
        modificationHandler.setEngine(this);

        registerEventHandlers();
    }

    private void registerEventHandlers() {
        eventLoop.register(EventType.STRATEGY_TIMER, strategy);
        eventLoop.register(EventType.EXECUTION_REPORT, this);
        eventLoop.register(EventType.CANCEL_ACK, this);
        eventLoop.register(EventType.CLIENT_MODIFICATION, this);
        eventLoop.register(EventType.CLIENT_CANCEL, this);
        eventLoop.register(EventType.MARKET_DATA_TICK, this);
        eventLoop.register(EventType.VENUE_REJECT, this);
    }

    @Override
    public void onEvent(Event event) {
        switch (event.getType()) {
            case EXECUTION_REPORT -> handleExecutionReport(event);
            case CANCEL_ACK -> handleCancelAck(event);
            case CLIENT_MODIFICATION -> handleClientModification(event);
            case CLIENT_CANCEL -> handleClientCancel(event);
            case MARKET_DATA_TICK -> strategy.onMarketData(event);
            case VENUE_REJECT -> handleVenueReject(event);
            default -> log.warn("Unhandled event type: {}", event.getType());
        }
    }

    private void handleExecutionReport(Event event) {
        String orderId = event.get("order_id");
        long fillQty = ((Number) event.get("fill_qty")).longValue();
        double fillPrice = ((Number) event.get("fill_price")).doubleValue();
        String execType = event.has("exec_type") ? event.get("exec_type") : "FILL";

        ChildOrder child = parentOrder.findChild(orderId);
        if (child == null) {
            log.error("Received fill for unknown order: {}", orderId);
            return;
        }

        if (modificationHandler.getState() == ModificationState.CANCELLING
                && child.getStatus() == OrderStatus.PENDING_CANCEL) {
            child.applyFill(fillQty, fillPrice, clock.now());
            modificationHandler.onFillDuringCancel(child, fillQty, fillPrice);
            return;
        }

        if (parentOrder.getStatus() == ParentOrder.ParentOrderStatus.CANCELLING
                && child.getStatus() == OrderStatus.PENDING_CANCEL) {
            child.applyFill(fillQty, fillPrice, clock.now());
            positionTracker.recordFill(child, fillQty, fillPrice);
            cancelRequestsSent--;
            checkCancelComplete();
            return;
        }

        // Late fill: cancel-ack arrived before an in-flight fill for the same order.
        // The order is already CANCELED but the venue executed before processing our cancel.
        // Position tracker MUST reflect all fills to prevent reconciliation breaks.
        if (child.getStatus() == OrderStatus.CANCELED) {
            log.warn("LATE FILL on canceled order {}: qty={}, price={}. " +
                    "Recording to maintain position accuracy.", orderId, fillQty, fillPrice);
            child.recordLateFill(fillQty, fillPrice, clock.now());
            positionTracker.recordFill(child, fillQty, fillPrice);

            if (positionTracker.isOverTraded()) {
                log.error("CRITICAL: Late fill on {} caused over-trade. filled={}, target={}",
                        orderId, positionTracker.getTotalFilled(), positionTracker.getTargetQuantity());
            }

            if (positionTracker.isComplete()) {
                completeExecution();
            }
            return;
        }

        child.applyFill(fillQty, fillPrice, clock.now());
        positionTracker.recordFill(child, fillQty, fillPrice);

        if (positionTracker.isComplete()) {
            completeExecution();
        }
    }

    private void handleCancelAck(Event event) {
        String orderId = event.get("order_id");
        long cumulativeQty = event.has("cumulative_qty") ? ((Number) event.get("cumulative_qty")).longValue() : 0;

        ChildOrder child = parentOrder.findChild(orderId);
        if (child == null) {
            log.error("Received cancel ack for unknown order: {}", orderId);
            return;
        }

        if (cumulativeQty > child.getFilledQuantity()) {
            long additionalFill = cumulativeQty - child.getFilledQuantity();
            child.applyFill(additionalFill, child.getLimitPrice(), clock.now());
            positionTracker.recordFill(child, additionalFill, child.getLimitPrice());
            if (child.getStatus() == OrderStatus.PARTIALLY_FILLED) {
                child.markPendingCancel();
            }
        }

        if (child.getStatus() != OrderStatus.FILLED) {
            child.applyCancelAck(clock.now());
        }

        if (modificationHandler.getState() == ModificationState.CANCELLING) {
            modificationHandler.onCancelAck(child);
            return;
        }

        if (parentOrder.getStatus() == ParentOrder.ParentOrderStatus.CANCELLING) {
            cancelRequestsSent--;
            checkCancelComplete();
        }
    }

    private void handleClientModification(Event event) {
        long newTarget = ((Number) event.get("new_target_quantity")).longValue();
        String reason = event.has("reason") ? event.get("reason") : "";

        ClientModification modification = new ClientModification(
                parentOrder.getOrderId(),
                parentOrder.getClientId(),
                newTarget,
                reason,
                clock.now()
        );

        if (newTarget < parentOrder.getTargetQuantity()) {
            parentOrder.setStatus(ParentOrder.ParentOrderStatus.CANCELLING_FOR_MODIFY);
            strategy.pause();
        }

        recentlySubmitted.clear();
        cancelRequestsSent = 0;
        modificationHandler.onClientModification(modification);
    }

    private void handleClientCancel(Event event) {
        parentOrder.setStatus(ParentOrder.ParentOrderStatus.CANCELLING);
        strategy.pause();

        List<ChildOrder> outstanding = parentOrder.getOutstandingChildren();
        cancelRequestsSent = outstanding.size();

        for (ChildOrder child : outstanding) {
            cancelChildOrder(child);
        }

        if (cancelRequestsSent == 0) {
            parentOrder.setStatus(ParentOrder.ParentOrderStatus.CANCELLED);
        }
    }

    private void handleVenueReject(Event event) {
        String orderId = event.get("order_id");
        String rejectReason = event.has("reject_reason") ? event.get("reject_reason") : "UNKNOWN";

        ChildOrder child = parentOrder.findChild(orderId);
        if (child == null) {
            log.error("Received reject for unknown order: {}", orderId);
            return;
        }

        child.applyReject(clock.now());
        log.warn("Order {} rejected by venue: {}", orderId, rejectReason);

        long remaining = positionTracker.getRemaining();
        if (remaining > 0 && !strategy.isPaused()) {
            List<ChildOrder> retryOrders = strategy.createSliceOrders(child.getQuantity());
            for (ChildOrder retry : retryOrders) {
                submitChildOrder(retry);
            }
            retrySubmitted = true;
        }
    }

    private void checkCancelComplete() {
        if (cancelRequestsSent <= 0) {
            parentOrder.setStatus(ParentOrder.ParentOrderStatus.CANCELLED);
        }
    }

    public void submitChildOrder(ChildOrder order) {
        parentOrder.addChild(order);
        order.markSubmitted();
        order.markAccepted();
        recentlySubmitted.add(order);

        VenueGateway gateway = venueRouter.getGateway(order.getVenue().getId());
        if (gateway != null) {
            gateway.submitOrder(order);
        }
    }

    public void cancelChildOrder(ChildOrder order) {
        if (order.isOutstanding()) {
            order.markPendingCancel();
            VenueGateway gateway = venueRouter.getGateway(order.getVenue().getId());
            if (gateway != null) {
                gateway.cancelOrder(order);
            }
        }
    }

    public void completeExecution() {
        parentOrder.setStatus(ParentOrder.ParentOrderStatus.COMPLETED);
        strategy.pause();
        log.info("Execution completed: filled={}, target={}", positionTracker.getTotalFilled(), parentOrder.getTargetQuantity());
    }

    public void resumeAfterModification() {
        parentOrder.setStatus(ParentOrder.ParentOrderStatus.EXECUTING);
        strategy.resume();
        strategy.recalculate();
    }

    public void notifyClient(ModificationRejection rejection) {
        rejections.add(rejection);
        log.info("Client notification: {}", rejection);
    }

    public boolean isExecuting() {
        return parentOrder.getStatus() == ParentOrder.ParentOrderStatus.EXECUTING;
    }

    public boolean isModifying() {
        return modificationHandler.getState() != ModificationState.IDLE;
    }

    public ParentOrder getParentOrder() {
        return parentOrder;
    }

    public TwapStrategy getStrategy() {
        return strategy;
    }

    public ModificationHandler getModificationHandler() {
        return modificationHandler;
    }

    public PositionTracker getPositionTracker() {
        return positionTracker;
    }

    public List<ChildOrder> getRecentlySubmitted() {
        return recentlySubmitted;
    }

    public boolean wasRetrySubmitted() {
        return retrySubmitted;
    }

    public void clearRetryFlag() {
        retrySubmitted = false;
    }

    public int getCancelRequestsSent() {
        return cancelRequestsSent;
    }

    public List<ModificationRejection> getRejections() {
        return rejections;
    }

    public VenueRouter getVenueRouter() {
        return venueRouter;
    }
}
