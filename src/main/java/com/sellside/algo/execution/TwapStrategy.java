package com.sellside.algo.execution;

import com.sellside.algo.core.Event;
import com.sellside.algo.core.EventListener;
import com.sellside.algo.core.EventLoop;
import com.sellside.algo.core.VirtualClock;
import com.sellside.algo.model.Price;
import com.sellside.algo.orders.ChildOrder;
import com.sellside.algo.orders.ParentOrder;
import com.sellside.algo.position.PositionTracker;
import com.sellside.algo.venue.VenueRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Time-Weighted Average Price execution strategy.
 *
 * Divides the parent order into equal time slices and submits child orders
 * at regular intervals. Adjusts participation based on market volume.
 *
 * Child order sizing per slice:
 *   base_qty = remaining_quantity / remaining_intervals
 *   adjusted_qty = min(base_qty, market_volume * participation_cap)
 *
 * Multi-venue routing:
 *   Orders distributed across venues based on configured weights and
 *   observed liquidity. Each slice may produce 1-3 child orders.
 */
public class TwapStrategy implements EventListener {

    private static final Logger log = LoggerFactory.getLogger(TwapStrategy.class);

    private static final double END_OF_DAY_THRESHOLD = 0.90;
    private static final double AGGRESSIVE_PARTICIPATION_MULTIPLIER = 2.0;

    private final ParentOrder parentOrder;
    private final PositionTracker positionTracker;
    private final VenueRouter venueRouter;
    private final EventLoop eventLoop;
    private final VirtualClock clock;

    private int totalSlices;
    private int completedSlices;
    private boolean paused;
    private Price currentMarketData;
    private ExecutionEngine engine;
    private boolean aggressive;

    public TwapStrategy(ParentOrder parentOrder, PositionTracker positionTracker,
                        VenueRouter venueRouter, EventLoop eventLoop, VirtualClock clock) {
        this.parentOrder = parentOrder;
        this.positionTracker = positionTracker;
        this.venueRouter = venueRouter;
        this.eventLoop = eventLoop;
        this.clock = clock;
        this.totalSlices = calculateTotalSlices();
        this.completedSlices = 0;
        this.paused = false;
        this.aggressive = false;
    }

    public void setEngine(ExecutionEngine engine) {
        this.engine = engine;
    }

    public void start() {
        log.info("Starting TWAP strategy: {} slices over {}", totalSlices, parentOrder.getHorizon());
        paused = false;
    }

    public void pause() {
        log.info("Pausing TWAP strategy at slice {}/{}", completedSlices, totalSlices);
        paused = true;
    }

    public void resume() {
        log.info("Resuming TWAP strategy at slice {}/{}", completedSlices, totalSlices);
        paused = false;
    }

    public void recalculate() {
        int remainingSlices = totalSlices - completedSlices;
        if (remainingSlices <= 0) {
            remainingSlices = 1;
        }
        log.info("Recalculated: {} remaining slices, {} remaining quantity",
                remainingSlices, positionTracker.getRemaining());
    }

    @Override
    public void onEvent(Event event) {
        onStrategyTimer(event);
    }

    public void onStrategyTimer(Event event) {
        if (paused) {
            log.debug("Strategy paused, skipping timer event");
            return;
        }

        if (positionTracker.isComplete()) {
            log.info("Position complete, no more slices needed");
            return;
        }

        long remaining = positionTracker.getRemaining();
        if (remaining <= 0) {
            return;
        }

        checkEndOfDayAcceleration();
        long sliceQty = calculateSliceQuantity(remaining);
        List<ChildOrder> sliceOrders = createSliceOrders(sliceQty);

        if (engine != null) {
            for (ChildOrder order : sliceOrders) {
                engine.submitChildOrder(order);
            }
        }

        completedSlices++;
    }

    public void onMarketData(Event event) {
        double price = event.get("price");
        long volumePerMin = ((Number) event.get("volume_per_min")).longValue();
        double spread = event.get("spread");
        this.currentMarketData = Price.fromMidAndSpread(price, spread, volumePerMin);
    }

    private void checkEndOfDayAcceleration() {
        long elapsed = clock.now() - parentOrder.getStartTimeNanos();
        long totalDuration = parentOrder.getHorizon().toNanos();
        double progress = (double) elapsed / totalDuration;

        if (progress >= END_OF_DAY_THRESHOLD) {
            long remaining = positionTracker.getRemaining();
            double remainingPct = (double) remaining / parentOrder.getTargetQuantity();
            if (remainingPct > 0.10) {
                aggressive = true;
                log.info("End-of-day acceleration: {}% elapsed, {}% remaining — switching to aggressive mode",
                        String.format("%.1f", progress * 100), String.format("%.1f", remainingPct * 100));
            }
        }
    }

    private long calculateSliceQuantity(long remaining) {
        int remainingSlices = Math.max(1, totalSlices - completedSlices);
        long baseQty = remaining / remainingSlices;

        if (currentMarketData != null) {
            long volumePerInterval = currentMarketData.getVolumePerMin()
                    * parentOrder.getInterval().toMinutes();
            double cap = aggressive
                    ? parentOrder.getParticipationCap() * AGGRESSIVE_PARTICIPATION_MULTIPLIER
                    : parentOrder.getParticipationCap();
            long maxByParticipation = (long) (volumePerInterval * cap);
            baseQty = Math.min(baseQty, maxByParticipation);
        }

        if (aggressive) {
            baseQty = Math.max(baseQty, remaining / Math.max(1, remainingSlices / 3));
        }

        return Math.max(baseQty, 1);
    }

    List<ChildOrder> createSliceOrders(long sliceQuantity) {
        List<VenueRouter.VenueOrder> venueOrders = venueRouter.routeSlice(sliceQuantity, parentOrder.getInstrument());
        List<ChildOrder> childOrders = new ArrayList<>();

        double price = currentMarketData != null ? currentMarketData.getMid() : 0.0;

        for (VenueRouter.VenueOrder vo : venueOrders) {
            String orderId = String.format("ord-%s-%03d-%s",
                    parentOrder.getInstrument().getSymbol().toLowerCase().replace("/", ""),
                    completedSlices + 1, vo.venue().getId());

            ChildOrder child = new ChildOrder(
                    orderId,
                    parentOrder.getOrderId(),
                    parentOrder.getInstrument(),
                    parentOrder.getSide(),
                    vo.quantity(),
                    price,
                    vo.venue(),
                    clock.now()
            );

            childOrders.add(child);
        }

        return childOrders;
    }

    private int calculateTotalSlices() {
        long horizonNanos = parentOrder.getHorizon().toNanos();
        long intervalNanos = parentOrder.getInterval().toNanos();
        return (int) (horizonNanos / intervalNanos);
    }

    public int getTotalSlices() {
        return totalSlices;
    }

    public int getCompletedSlices() {
        return completedSlices;
    }

    public void setCompletedSlices(int completedSlices) {
        this.completedSlices = completedSlices;
    }

    public boolean isPaused() {
        return paused;
    }

    public boolean isAggressive() {
        return aggressive;
    }

    public void setCurrentMarketData(Price price) {
        this.currentMarketData = price;
    }
}
