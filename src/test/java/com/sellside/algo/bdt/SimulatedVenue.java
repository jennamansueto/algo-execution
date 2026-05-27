package com.sellside.algo.bdt;

import com.sellside.algo.core.Event;
import com.sellside.algo.core.EventLoop;
import com.sellside.algo.core.EventType;
import com.sellside.algo.orders.ChildOrder;
import com.sellside.algo.venue.VenueGateway;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

/**
 * Simulated venue that responds to order/cancel requests based on
 * pre-configured behavior in the scenario YAML.
 *
 * When the execution engine sends a cancel request to this venue,
 * the simulated venue schedules a response event at (now + latency).
 * The response type is determined by the scenario configuration.
 */
public class SimulatedVenue implements VenueGateway {

    private final String venueId;
    private final Duration defaultLatency;
    private final EventLoop eventLoop;

    public SimulatedVenue(String venueId, Duration defaultLatency, EventLoop eventLoop) {
        this.venueId = venueId;
        this.defaultLatency = defaultLatency;
        this.eventLoop = eventLoop;
    }

    @Override
    public void submitOrder(ChildOrder order) {
        // In BDT mode, venue responses are driven by the scenario YAML,
        // not auto-generated. This is intentionally a no-op.
    }

    @Override
    public void cancelOrder(ChildOrder order) {
        // In BDT mode, cancel responses are driven by the scenario YAML.
    }

    @Override
    public void modifyOrder(ChildOrder order, long newQuantity, double newPrice) {
        // In BDT mode, modify responses are driven by the scenario YAML.
    }

    @Override
    public String getVenueId() {
        return venueId;
    }

    @Override
    public Duration getTypicalLatency() {
        return defaultLatency;
    }
}
