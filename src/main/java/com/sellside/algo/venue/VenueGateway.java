package com.sellside.algo.venue;

import com.sellside.algo.orders.ChildOrder;

import java.time.Duration;

/**
 * Interface for venue communication. In production, this would be a FIX
 * session. In simulation, it's a configurable mock.
 */
public interface VenueGateway {
    void submitOrder(ChildOrder order);
    void cancelOrder(ChildOrder order);
    void modifyOrder(ChildOrder order, long newQuantity, double newPrice);

    String getVenueId();
    Duration getTypicalLatency();
}
