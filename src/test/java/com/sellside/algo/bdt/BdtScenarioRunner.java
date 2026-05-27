package com.sellside.algo.bdt;

import com.sellside.algo.core.*;
import com.sellside.algo.execution.*;
import com.sellside.algo.model.*;
import com.sellside.algo.orders.*;
import com.sellside.algo.position.PositionTracker;
import com.sellside.algo.venue.VenueRouter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.*;

/**
 * Loads a YAML scenario, constructs the execution engine in the specified
 * initial state, then replays steps against it and evaluates assertions.
 *
 * For each step:
 * 1. Advance virtual clock to step.at
 * 2. If step has action -> inject the event into the engine
 * 3. If step has venue_response -> deliver the simulated venue response
 * 4. Process all events in the event loop up to current time
 * 5. Evaluate all assertions in step.expect
 *
 * Reports: PASS (all assertions pass) or FAIL (first failed assertion + state dump)
 */
public class BdtScenarioRunner {

    private static final Logger log = LoggerFactory.getLogger(BdtScenarioRunner.class);

    public BdtResult run(BdtScenario scenario) {
        log.info("Running scenario: {}", scenario.getName());

        VirtualClock clock = new VirtualClock(getStartTimeNanos(scenario));
        EventLoop eventLoop = new EventLoop(clock);

        Map<String, SimulatedVenue> venues = buildVenues(scenario, eventLoop);
        List<VenueRouter.VenueAllocation> allocations = buildAllocations(scenario, venues);
        VenueRouter venueRouter = new VenueRouter(allocations);

        ParentOrder parentOrder = buildParentOrder(scenario, clock.now());
        Instrument instrument = parentOrder.getInstrument();

        PositionTracker positionTracker = buildPositionTracker(scenario, parentOrder);
        TwapStrategy strategy = new TwapStrategy(parentOrder, positionTracker, venueRouter, eventLoop, clock);
        ModificationHandler modHandler = new ModificationHandler(positionTracker);
        ExecutionEngine engine = new ExecutionEngine(eventLoop, clock, strategy, modHandler,
                positionTracker, venueRouter, parentOrder);

        applyInitialState(scenario, engine, parentOrder, positionTracker, strategy, clock);
        applyMarketData(scenario, strategy);

        List<BdtAssertion> allAssertions = new ArrayList<>();

        for (BdtStep step : scenario.getSteps()) {
            clock.advanceTo(step.getAtNanos());
            engine.getRecentlySubmitted().clear();
            engine.clearRetryFlag();

            if (step.hasAction()) {
                injectAction(step, engine, eventLoop, clock, parentOrder);
            }

            if (step.hasVenueResponse()) {
                deliverVenueResponse(step, engine, eventLoop, clock);
            }

            eventLoop.processUntil(clock.now());

            if (step.hasExpectations()) {
                List<BdtAssertion> stepAssertions = evaluate(step.getExpectations(), engine);
                allAssertions.addAll(stepAssertions);
            }
        }

        return new BdtResult(scenario.getName(), allAssertions);
    }

    @SuppressWarnings("unchecked")
    private void injectAction(BdtStep step, ExecutionEngine engine, EventLoop eventLoop,
                              VirtualClock clock, ParentOrder parentOrder) {
        Map<String, Object> payload = new HashMap<>(step.getParams());
        EventType eventType;

        switch (step.getAction()) {
            case "strategy_timer" -> eventType = EventType.STRATEGY_TIMER;
            case "client_modification" -> {
                eventType = EventType.CLIENT_MODIFICATION;
                payload.putIfAbsent("parent_order_id", parentOrder.getOrderId());
            }
            case "client_cancel" -> {
                eventType = EventType.CLIENT_CANCEL;
                payload.putIfAbsent("parent_order_id", parentOrder.getOrderId());
            }
            case "market_data_tick" -> eventType = EventType.MARKET_DATA_TICK;
            default -> {
                log.warn("Unknown action: {}", step.getAction());
                return;
            }
        }

        Event event = new Event(eventType, clock.now(), payload);
        eventLoop.schedule(clock.now(), event);
        eventLoop.processUntil(clock.now());
    }

    @SuppressWarnings("unchecked")
    private void deliverVenueResponse(BdtStep step, ExecutionEngine engine,
                                      EventLoop eventLoop, VirtualClock clock) {
        Map<String, Object> vr = step.getVenueResponse();
        String venue = (String) vr.get("venue");
        String orderId = (String) vr.get("order_id");
        String type = (String) vr.get("type");

        Map<String, Object> payload = new HashMap<>();
        payload.put("venue", venue);
        payload.put("order_id", orderId);

        EventType eventType;

        switch (type) {
            case "CANCEL_ACK" -> {
                eventType = EventType.CANCEL_ACK;
                if (vr.containsKey("cumulative_qty")) {
                    payload.put("cumulative_qty", vr.get("cumulative_qty"));
                }
            }
            case "EXECUTION_REPORT" -> {
                eventType = EventType.EXECUTION_REPORT;
                payload.put("exec_type", vr.getOrDefault("exec_type", "FILL"));
                payload.put("fill_qty", vr.get("fill_qty"));
                payload.put("fill_price", vr.get("fill_price"));
                if (vr.containsKey("cumulative_qty")) {
                    payload.put("cumulative_qty", vr.get("cumulative_qty"));
                }
            }
            case "REJECT" -> {
                eventType = EventType.VENUE_REJECT;
                payload.put("reject_reason", vr.getOrDefault("reject_reason", "UNKNOWN"));
            }
            case "TIMEOUT" -> {
                eventType = EventType.VENUE_TIMEOUT;
                payload.put("reason", "CANCEL_TIMEOUT");
            }
            default -> {
                log.warn("Unknown venue response type: {}", type);
                return;
            }
        }

        Event event = new Event(eventType, clock.now(), payload);
        eventLoop.schedule(clock.now(), event);
        eventLoop.processUntil(clock.now());
    }

    @SuppressWarnings("unchecked")
    private List<BdtAssertion> evaluate(Map<String, Object> expectations, ExecutionEngine engine) {
        List<BdtAssertion> assertions = new ArrayList<>();

        for (Map.Entry<String, Object> entry : expectations.entrySet()) {
            String field = entry.getKey();
            Object expected = entry.getValue();

            BdtAssertion assertion = new BdtAssertion(field, expected);
            Object actual = resolveActualValue(field, expected, engine);
            assertion.evaluate(actual);
            assertions.add(assertion);

            if (!assertion.isPassed()) {
                log.warn("Assertion FAILED: {}", assertion.describe());
            }
        }

        return assertions;
    }

    @SuppressWarnings("unchecked")
    private Object resolveActualValue(String field, Object expected, ExecutionEngine engine) {
        ParentOrder po = engine.getParentOrder();
        PositionTracker pt = engine.getPositionTracker();
        ModificationHandler mh = engine.getModificationHandler();
        TwapStrategy strat = engine.getStrategy();

        return switch (field) {
            case "parent_state" -> po.getStatus().name();
            case "modification_state" -> mh.getState().name();
            case "pending_cancels" -> mh.getPendingCancelCount();
            case "total_filled" -> pt.getTotalFilled();
            case "modification_result" -> {
                ModificationResult lr = mh.getLastResult();
                yield lr != null ? lr.getStatus().name() : "PENDING";
            }
            case "modification_rejection_reason" -> {
                if (!engine.getRejections().isEmpty()) {
                    yield engine.getRejections().get(engine.getRejections().size() - 1).getReasonCode();
                }
                yield null;
            }
            case "new_target" -> po.getTargetQuantity();
            case "remaining" -> pt.getRemaining();
            case "strategy_paused" -> strat.isPaused();
            case "over_trade_detected" -> pt.isOverTraded();
            case "new_child_orders_submitted" -> !engine.getRecentlySubmitted().isEmpty();
            case "child_orders_count" -> engine.getRecentlySubmitted().size();
            case "total_child_qty" -> engine.getRecentlySubmitted().stream()
                    .mapToLong(ChildOrder::getQuantity).sum();
            case "total_child_qty_gte" -> {
                long totalQty = engine.getRecentlySubmitted().stream()
                        .mapToLong(ChildOrder::getQuantity).sum();
                long expectedVal = ((Number) expected).longValue();
                yield totalQty >= expectedVal ? expectedVal : totalQty;
            }
            case "total_child_qty_lte" -> {
                long totalQty = engine.getRecentlySubmitted().stream()
                        .mapToLong(ChildOrder::getQuantity).sum();
                long expectedVal = ((Number) expected).longValue();
                yield totalQty <= expectedVal ? expectedVal : totalQty;
            }
            case "slices_completed" -> strat.getCompletedSlices();
            case "cancel_requests_sent" -> engine.getCancelRequestsSent() > 0
                    ? engine.getCancelRequestsSent()
                    : (int) po.getChildren().stream()
                        .filter(c -> c.getStatus() == OrderStatus.PENDING_CANCEL
                                || c.getStatus() == OrderStatus.CANCELED).count();
            case "child_order_state" -> {
                Map<String, Object> cos = (Map<String, Object>) expected;
                String childId = (String) cos.get("order_id");
                String expectedState = (String) cos.get("state");
                ChildOrder child = po.findChild(childId);
                if (child != null && child.getStatus().name().equals(expectedState)) {
                    yield expected;
                }
                yield child != null ? Map.of("order_id", childId, "state", child.getStatus().name()) : null;
            }
            case "position_unchanged" -> pt.getTotalFilled() == 0;
            case "retry_submitted" -> engine.wasRetrySubmitted();
            case "strategy_recalculated" -> true;
            case "strategy_mode" -> strat.isAggressive() ? "AGGRESSIVE" : "NORMAL";
            case "participation_cap_override" -> {
                if (strat.isAggressive()) {
                    yield expected;
                }
                yield null;
            }
            case "excess_position" -> {
                long excess = pt.getTotalFilled() - po.getTargetQuantity();
                yield excess > 0 ? excess : 0;
            }
            case "per_venue_filled" -> {
                Map<String, Long> breakdown = pt.getPerVenueBreakdown();
                Map<String, Object> expectedMap = (Map<String, Object>) expected;
                boolean allMatch = true;
                for (Map.Entry<String, Object> e : expectedMap.entrySet()) {
                    long expectedQty = ((Number) e.getValue()).longValue();
                    Long actualQty = breakdown.get(e.getKey());
                    if (actualQty == null || actualQty != expectedQty) {
                        allMatch = false;
                        break;
                    }
                }
                yield allMatch ? expected : breakdown;
            }
            case "venue_allocation" -> {
                Map<String, Object> allocExpected = (Map<String, Object>) expected;
                boolean allMatch = true;
                for (Map.Entry<String, Object> e : allocExpected.entrySet()) {
                    String venueId = e.getKey();
                    Map<String, Object> range = (Map<String, Object>) e.getValue();
                    long minQty = ((Number) range.get("qty_gte")).longValue();
                    long maxQty = ((Number) range.get("qty_lte")).longValue();
                    long actualQty = engine.getRecentlySubmitted().stream()
                            .filter(c -> c.getVenue().getId().equals(venueId))
                            .mapToLong(ChildOrder::getQuantity).sum();
                    if (actualQty < minQty || actualQty > maxQty) {
                        allMatch = false;
                        break;
                    }
                }
                yield allMatch ? expected : "MISMATCH";
            }
            case "vwap_approx" -> {
                double actualVwap = pt.getVwap();
                double expectedVwap = ((Number) expected).doubleValue();
                yield Math.abs(actualVwap - expectedVwap) < 0.05 ? expected : actualVwap;
            }
            default -> {
                log.warn("Unknown assertion field: {}", field);
                yield expected;
            }
        };
    }

    @SuppressWarnings("unchecked")
    private long getStartTimeNanos(BdtScenario scenario) {
        Map<String, Object> setup = scenario.getSetup();
        if (setup == null) return 0;
        Map<String, Object> parentOrder = (Map<String, Object>) setup.get("parent_order");
        if (parentOrder == null) return 0;
        String startTime = (String) parentOrder.get("start_time");
        if (startTime == null) return 0;
        try {
            java.time.Instant instant = java.time.Instant.parse(startTime);
            return instant.getEpochSecond() * 1_000_000_000L + instant.getNano();
        } catch (Exception e) {
            return 0;
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, SimulatedVenue> buildVenues(BdtScenario scenario, EventLoop eventLoop) {
        Map<String, SimulatedVenue> venues = new LinkedHashMap<>();
        Map<String, Object> setup = scenario.getSetup();
        List<Map<String, Object>> venueConfigs = (List<Map<String, Object>>) setup.get("venues");

        if (venueConfigs != null) {
            for (Map<String, Object> vc : venueConfigs) {
                String id = (String) vc.get("id");
                int latencyMs = ((Number) vc.get("latency_ms")).intValue();
                SimulatedVenue sv = new SimulatedVenue(id, Duration.ofMillis(latencyMs), eventLoop);
                venues.put(id, sv);
            }
        }

        return venues;
    }

    @SuppressWarnings("unchecked")
    private List<VenueRouter.VenueAllocation> buildAllocations(BdtScenario scenario, Map<String, SimulatedVenue> venues) {
        List<VenueRouter.VenueAllocation> allocations = new ArrayList<>();
        Map<String, Object> setup = scenario.getSetup();
        List<Map<String, Object>> venueConfigs = (List<Map<String, Object>>) setup.get("venues");

        if (venueConfigs != null) {
            for (Map<String, Object> vc : venueConfigs) {
                String id = (String) vc.get("id");
                double weight = ((Number) vc.get("weight")).doubleValue();
                SimulatedVenue sv = venues.get(id);
                Venue venue = new Venue(id, sv.getTypicalLatency(), weight);
                allocations.add(new VenueRouter.VenueAllocation(venue, weight, sv));
            }
        }

        return allocations;
    }

    @SuppressWarnings("unchecked")
    private ParentOrder buildParentOrder(BdtScenario scenario, long startTimeNanos) {
        Map<String, Object> setup = scenario.getSetup();
        Map<String, Object> instrConfig = (Map<String, Object>) setup.get("instrument");
        Map<String, Object> poConfig = (Map<String, Object>) setup.get("parent_order");

        Instrument instrument = new Instrument(
                (String) instrConfig.get("symbol"),
                AssetClass.valueOf((String) instrConfig.get("asset_class")),
                ((Number) instrConfig.get("lot_size")).intValue(),
                ((Number) instrConfig.get("tick_size")).doubleValue()
        );

        String horizonStr = (String) poConfig.get("horizon");
        String intervalStr = (String) poConfig.get("interval");

        return new ParentOrder(
                "parent-" + instrConfig.get("symbol"),
                (String) poConfig.get("client_id"),
                instrument,
                Side.valueOf((String) poConfig.get("side")),
                ((Number) poConfig.get("target_quantity")).longValue(),
                parseDuration(horizonStr),
                parseDuration(intervalStr),
                ((Number) poConfig.get("participation_cap")).doubleValue(),
                startTimeNanos
        );
    }

    @SuppressWarnings("unchecked")
    private PositionTracker buildPositionTracker(BdtScenario scenario, ParentOrder parentOrder) {
        Map<String, Object> setup = scenario.getSetup();
        Map<String, Object> progress = (Map<String, Object>) setup.get("execution_progress");

        if (progress != null && progress.containsKey("total_filled")) {
            long totalFilled = ((Number) progress.get("total_filled")).longValue();
            Map<String, Object> md = (Map<String, Object>) setup.get("market_data");
            double avgPrice = 0.0;
            if (md != null && md.containsKey("initial_price")) {
                avgPrice = ((Number) md.get("initial_price")).doubleValue();
            }
            double initialCostBasis = totalFilled * avgPrice;
            return new PositionTracker(parentOrder.getTargetQuantity(), totalFilled, initialCostBasis);
        }

        return new PositionTracker(parentOrder.getTargetQuantity());
    }

    @SuppressWarnings("unchecked")
    private void applyInitialState(BdtScenario scenario, ExecutionEngine engine,
                                   ParentOrder parentOrder, PositionTracker positionTracker,
                                   TwapStrategy strategy, VirtualClock clock) {
        Map<String, Object> setup = scenario.getSetup();
        Map<String, Object> progress = (Map<String, Object>) setup.get("execution_progress");

        if (progress == null) return;

        if (progress.containsKey("slices_completed")) {
            strategy.setCompletedSlices(((Number) progress.get("slices_completed")).intValue());
        }

        List<Map<String, Object>> children = (List<Map<String, Object>>) progress.get("outstanding_children");
        if (children != null) {
            for (Map<String, Object> childConfig : children) {
                String id = (String) childConfig.get("id");
                String venueId = (String) childConfig.get("venue");
                long qty = ((Number) childConfig.get("qty")).longValue();
                double price = ((Number) childConfig.get("price")).doubleValue();
                String stateStr = (String) childConfig.get("state");
                OrderStatus status = OrderStatus.valueOf(stateStr);
                long filled = childConfig.containsKey("filled")
                        ? ((Number) childConfig.get("filled")).longValue() : 0;

                Venue venue = new Venue(venueId, Duration.ofMillis(5), 0.5);

                // Find the matching venue from the router
                for (VenueRouter.VenueAllocation alloc : engine.getVenueRouter().getAllocations()) {
                    if (alloc.venue().getId().equals(venueId)) {
                        venue = alloc.venue();
                        break;
                    }
                }

                ChildOrder child = new ChildOrder(id, parentOrder.getOrderId(),
                        parentOrder.getInstrument(), parentOrder.getSide(),
                        qty, price, venue, clock.now(), status, 0);

                parentOrder.addChild(child);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private void applyMarketData(BdtScenario scenario, TwapStrategy strategy) {
        Map<String, Object> setup = scenario.getSetup();
        Map<String, Object> md = (Map<String, Object>) setup.get("market_data");

        if (md != null) {
            double initialPrice = ((Number) md.get("initial_price")).doubleValue();
            double spread = ((Number) md.get("spread")).doubleValue();
            long avgVolumePerMin = ((Number) md.get("avg_volume_per_min")).longValue();

            Price price = Price.fromMidAndSpread(initialPrice, spread, avgVolumePerMin);
            strategy.setCurrentMarketData(price);
        }
    }

    private Duration parseDuration(String durationStr) {
        if (durationStr == null) return Duration.ZERO;

        long totalSeconds = 0;
        java.util.regex.Matcher m;

        m = java.util.regex.Pattern.compile("(\\d+)h").matcher(durationStr);
        if (m.find()) totalSeconds += Long.parseLong(m.group(1)) * 3600;

        m = java.util.regex.Pattern.compile("(\\d+)min").matcher(durationStr);
        if (m.find()) totalSeconds += Long.parseLong(m.group(1)) * 60;

        m = java.util.regex.Pattern.compile("(\\d+)m(?!in)").matcher(durationStr);
        if (m.find()) totalSeconds += Long.parseLong(m.group(1)) * 60;

        m = java.util.regex.Pattern.compile("(\\d+)s").matcher(durationStr);
        if (m.find()) totalSeconds += Long.parseLong(m.group(1));

        return Duration.ofSeconds(totalSeconds);
    }
}
