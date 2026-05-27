package com.sellside.algo.model;

import java.time.Duration;

public class Venue {

    private final String id;
    private final Duration typicalLatency;
    private final double routingWeight;

    public Venue(String id, Duration typicalLatency, double routingWeight) {
        this.id = id;
        this.typicalLatency = typicalLatency;
        this.routingWeight = routingWeight;
    }

    public String getId() {
        return id;
    }

    public Duration getTypicalLatency() {
        return typicalLatency;
    }

    public double getRoutingWeight() {
        return routingWeight;
    }

    @Override
    public String toString() {
        return id;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Venue venue = (Venue) o;
        return id.equals(venue.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }
}
