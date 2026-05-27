package com.sellside.algo.bdt;

import java.util.Collections;
import java.util.Map;

public class BdtStep {

    private final long atNanos;
    private final String action;
    private final Map<String, Object> params;
    private final Map<String, Object> venueResponse;
    private final Map<String, Object> expectations;

    public BdtStep(long atNanos, String action, Map<String, Object> params,
                   Map<String, Object> venueResponse, Map<String, Object> expectations) {
        this.atNanos = atNanos;
        this.action = action;
        this.params = params != null ? params : Collections.emptyMap();
        this.venueResponse = venueResponse;
        this.expectations = expectations != null ? expectations : Collections.emptyMap();
    }

    public long getAtNanos() {
        return atNanos;
    }

    public String getAction() {
        return action;
    }

    public Map<String, Object> getParams() {
        return params;
    }

    public Map<String, Object> getVenueResponse() {
        return venueResponse;
    }

    public Map<String, Object> getExpectations() {
        return expectations;
    }

    public boolean hasAction() {
        return action != null && !action.isEmpty();
    }

    public boolean hasVenueResponse() {
        return venueResponse != null && !venueResponse.isEmpty();
    }

    public boolean hasExpectations() {
        return !expectations.isEmpty();
    }
}
