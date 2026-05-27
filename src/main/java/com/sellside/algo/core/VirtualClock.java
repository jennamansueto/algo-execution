package com.sellside.algo.core;

import java.time.Duration;
import java.time.Instant;

/**
 * Deterministic clock for simulation. All system components reference this
 * instead of System.currentTimeMillis(). Supports nanosecond precision.
 */
public class VirtualClock {

    private long currentTimeNanos;

    public VirtualClock(long initialTimeNanos) {
        this.currentTimeNanos = initialTimeNanos;
    }

    public long now() {
        return currentTimeNanos;
    }

    public Instant nowAsInstant() {
        long epochSeconds = currentTimeNanos / 1_000_000_000L;
        int nanoAdjustment = (int) (currentTimeNanos % 1_000_000_000L);
        return Instant.ofEpochSecond(epochSeconds, nanoAdjustment);
    }

    public void advanceTo(long nanos) {
        if (nanos >= currentTimeNanos) {
            this.currentTimeNanos = nanos;
        }
    }

    public void advanceBy(Duration duration) {
        this.currentTimeNanos += duration.toNanos();
    }
}
