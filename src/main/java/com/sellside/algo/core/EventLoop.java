package com.sellside.algo.core;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.*;

/**
 * Priority-queue-based event processor. Events are ordered by scheduled time,
 * then by insertion order for same-timestamp events (deterministic).
 *
 * The event loop does NOT run in real-time. It advances the clock to each
 * next event and processes it synchronously. This makes tests fully
 * reproducible.
 */
public class EventLoop {

    private static final Logger log = LoggerFactory.getLogger(EventLoop.class);

    private final VirtualClock clock;
    private final PriorityQueue<ScheduledEvent> queue;
    private final Map<EventType, List<EventListener>> listeners;
    private long sequenceCounter;

    public EventLoop(VirtualClock clock) {
        this.clock = clock;
        this.queue = new PriorityQueue<>();
        this.listeners = new EnumMap<>(EventType.class);
        this.sequenceCounter = 0;
    }

    public void schedule(long timeNanos, Event event) {
        queue.add(new ScheduledEvent(timeNanos, sequenceCounter++, event));
    }

    public void scheduleAfter(Duration delay, Event event) {
        long targetTime = clock.now() + delay.toNanos();
        schedule(targetTime, event);
    }

    public void processNext() {
        if (queue.isEmpty()) {
            return;
        }
        ScheduledEvent next = queue.poll();
        clock.advanceTo(next.scheduledTime);
        dispatch(next.event);
    }

    public void processUntil(long timeNanos) {
        while (!queue.isEmpty() && queue.peek().scheduledTime <= timeNanos) {
            ScheduledEvent next = queue.poll();
            clock.advanceTo(next.scheduledTime);
            dispatch(next.event);
        }
    }

    public boolean hasNext() {
        return !queue.isEmpty();
    }

    public long nextEventTime() {
        if (queue.isEmpty()) {
            throw new NoSuchElementException("No events in queue");
        }
        return queue.peek().scheduledTime;
    }

    public void register(EventType type, EventListener listener) {
        listeners.computeIfAbsent(type, k -> new ArrayList<>()).add(listener);
    }

    private void dispatch(Event event) {
        List<EventListener> handlers = listeners.get(event.getType());
        if (handlers != null) {
            for (EventListener listener : handlers) {
                try {
                    listener.onEvent(event);
                } catch (Exception e) {
                    log.error("Error processing event {}: {}", event.getType(), e.getMessage(), e);
                }
            }
        }
    }

    public VirtualClock getClock() {
        return clock;
    }

    private static class ScheduledEvent implements Comparable<ScheduledEvent> {
        final long scheduledTime;
        final long sequence;
        final Event event;

        ScheduledEvent(long scheduledTime, long sequence, Event event) {
            this.scheduledTime = scheduledTime;
            this.sequence = sequence;
            this.event = event;
        }

        @Override
        public int compareTo(ScheduledEvent other) {
            int cmp = Long.compare(this.scheduledTime, other.scheduledTime);
            if (cmp != 0) return cmp;
            return Long.compare(this.sequence, other.sequence);
        }
    }
}
