package com.sellside.algo.execution;

import com.sellside.algo.core.Event;
import com.sellside.algo.core.EventLoop;
import com.sellside.algo.core.EventType;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

public class StrategyTimer {

    private final EventLoop eventLoop;
    private final Duration interval;
    private final long startTimeNanos;
    private final long endTimeNanos;
    private int sliceIndex;

    public StrategyTimer(EventLoop eventLoop, Duration interval, long startTimeNanos, long endTimeNanos) {
        this.eventLoop = eventLoop;
        this.interval = interval;
        this.startTimeNanos = startTimeNanos;
        this.endTimeNanos = endTimeNanos;
        this.sliceIndex = 0;
    }

    public void scheduleNextSlice() {
        long nextTime = startTimeNanos + (long) sliceIndex * interval.toNanos();
        if (nextTime <= endTimeNanos) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("slice_index", sliceIndex);
            eventLoop.schedule(nextTime, new Event(EventType.STRATEGY_TIMER, nextTime, payload));
            sliceIndex++;
        }
    }

    public void scheduleAllSlices() {
        int totalSlices = (int) ((endTimeNanos - startTimeNanos) / interval.toNanos()) + 1;
        for (int i = 0; i < totalSlices; i++) {
            long nextTime = startTimeNanos + (long) i * interval.toNanos();
            if (nextTime <= endTimeNanos) {
                Map<String, Object> payload = new HashMap<>();
                payload.put("slice_index", i);
                eventLoop.schedule(nextTime, new Event(EventType.STRATEGY_TIMER, nextTime, payload));
            }
        }
    }

    public int getSliceIndex() {
        return sliceIndex;
    }

    public int getTotalSlices() {
        return (int) ((endTimeNanos - startTimeNanos) / interval.toNanos()) + 1;
    }
}
