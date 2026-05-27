package com.sellside.algo.execution;

import com.sellside.algo.client.ClientModification;
import com.sellside.algo.client.ModificationRejection;
import com.sellside.algo.orders.ChildOrder;
import com.sellside.algo.position.PositionTracker;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Manages the lifecycle of client modification requests.
 *
 * Workflow:
 * 1. Client sends modification (e.g., reduce target from 75000 to 60000)
 * 2. Handler snapshots current position
 * 3. Handler cancels ALL outstanding child orders
 * 4. Handler waits for all cancel responses (acks or fills)
 * 5. Handler evaluates: current position vs new target
 * 6. Accept (resume with adjusted params) or Reject (over-traded)
 *
 * See docs/modification_handler.md for known considerations around
 * concurrent events during the cancellation phase.
 */
public class ModificationHandler {

    private static final Logger log = LoggerFactory.getLogger(ModificationHandler.class);

    private ModificationState state;
    private ClientModification pendingModification;
    private int pendingCancelCount;
    private long positionAtModifyStart;
    private final PositionTracker positionTracker;
    private ExecutionEngine engine;

    private ModificationResult lastResult;

    public ModificationHandler(PositionTracker positionTracker) {
        this.positionTracker = positionTracker;
        this.state = ModificationState.IDLE;
    }

    public void setEngine(ExecutionEngine engine) {
        this.engine = engine;
    }

    /**
     * Entry point: client requests a modification.
     */
    public ModificationResult onClientModification(ClientModification modification) {
        if (state != ModificationState.IDLE) {
            log.warn("Rejecting modification: handler busy in state {}, pendingCancelCount={}",
                    state, pendingCancelCount);
            this.lastResult = ModificationResult.rejected("MODIFICATION_IN_PROGRESS",
                    positionTracker.getTotalFilled(), modification.getNewTargetQuantity());
            return lastResult;
        }

        this.state = ModificationState.CANCELLING;
        this.pendingModification = modification;
        this.positionAtModifyStart = positionTracker.getTotalFilled();

        long newTarget = modification.getNewTargetQuantity();
        long currentTarget = positionTracker.getTargetQuantity();

        if (newTarget > currentTarget) {
            return handleIncrease(modification);
        }

        List<ChildOrder> outstanding = engine.getParentOrder().getOutstandingChildren();
        this.pendingCancelCount = outstanding.size();

        log.info("Modification requested: {} -> {}, cancelling {} outstanding children",
                currentTarget, newTarget, pendingCancelCount);

        if (pendingCancelCount == 0) {
            evaluateModification();
            return lastResult;
        }

        for (ChildOrder child : outstanding) {
            engine.cancelChildOrder(child);
        }

        return ModificationResult.pending();
    }

    private ModificationResult handleIncrease(ClientModification modification) {
        this.state = ModificationState.EVALUATING;
        long currentPosition = positionTracker.getTotalFilled();
        long newTarget = modification.getNewTargetQuantity();

        accept(currentPosition, newTarget);
        engine.getStrategy().recalculate();
        return lastResult;
    }

    /**
     * Called when a child order cancel is acknowledged by the venue.
     */
    public void onCancelAck(ChildOrder order) {
        if (state != ModificationState.CANCELLING) {
            log.warn("Ignoring stale cancel-ack in state {}: {}", state, order.getOrderId());
            return;
        }
        pendingCancelCount--;
        if (pendingCancelCount < 0) {
            log.error("pendingCancelCount went negative ({}), resetting to 0", pendingCancelCount);
            pendingCancelCount = 0;
            return;
        }
        checkAllCancelsResolved();
    }

    /**
     * Called when a child order is FILLED instead of cancelled (race condition).
     * The venue processed a fill before our cancel request arrived.
     */
    public void onFillDuringCancel(ChildOrder order, long filledQty, double price) {
        if (state != ModificationState.CANCELLING) {
            log.warn("Ignoring stale fill-during-cancel in state {}: {}", state, order.getOrderId());
            positionTracker.recordFill(order, filledQty, price);
            return;
        }
        positionTracker.recordFill(order, filledQty, price);
        pendingCancelCount--;
        if (pendingCancelCount < 0) {
            log.error("pendingCancelCount went negative ({}), resetting to 0", pendingCancelCount);
            pendingCancelCount = 0;
            return;
        }
        checkAllCancelsResolved();
    }

    /**
     * Called when all outstanding cancels have been resolved (ack or fill).
     */
    private void checkAllCancelsResolved() {
        if (pendingCancelCount == 0) {
            evaluateModification();
        }
    }

    /**
     * Evaluates whether the modification is feasible given current position.
     */
    private void evaluateModification() {
        this.state = ModificationState.EVALUATING;

        long currentPosition = positionTracker.getTotalFilled();
        long newTarget = pendingModification.getNewTargetQuantity();

        log.info("Evaluating modification: position={}, newTarget={}", currentPosition, newTarget);

        if (currentPosition > newTarget) {
            reject(currentPosition, newTarget);
        } else {
            accept(currentPosition, newTarget);
        }
    }

    private void accept(long currentPosition, long newTarget) {
        this.state = ModificationState.ACCEPTING;
        engine.getParentOrder().updateTarget(newTarget);
        positionTracker.updateTarget(newTarget);

        log.info("Modification accepted: new target={}, remaining={}", newTarget, newTarget - currentPosition);

        if (currentPosition >= newTarget) {
            engine.completeExecution();
        } else {
            engine.resumeAfterModification();
        }

        this.lastResult = ModificationResult.accepted(currentPosition, newTarget);
        this.state = ModificationState.IDLE;
    }

    private void reject(long currentPosition, long newTarget) {
        this.state = ModificationState.REJECTING;

        long originalTarget = engine.getParentOrder().getTargetQuantity();
        positionTracker.updateTarget(newTarget);

        engine.notifyClient(new ModificationRejection(
                pendingModification,
                "POSITION_EXCEEDS_TARGET",
                String.format("Current filled %d exceeds new target %d", currentPosition, newTarget)
        ));

        log.warn("Modification rejected: position {} exceeds target {}", currentPosition, newTarget);

        positionTracker.updateTarget(originalTarget);
        engine.resumeAfterModification();
        this.lastResult = ModificationResult.rejected("POSITION_EXCEEDS_TARGET", currentPosition, newTarget);
        this.state = ModificationState.IDLE;
    }

    public ModificationState getState() {
        return state;
    }

    public int getPendingCancelCount() {
        return pendingCancelCount;
    }

    public ModificationResult getLastResult() {
        return lastResult;
    }

    public ClientModification getPendingModification() {
        return pendingModification;
    }
}
