package com.sellside.algo.core;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public class Event {

    private final EventType type;
    private final long timestamp;
    private final Map<String, Object> payload;

    public Event(EventType type, long timestamp) {
        this(type, timestamp, Collections.emptyMap());
    }

    public Event(EventType type, long timestamp, Map<String, Object> payload) {
        this.type = type;
        this.timestamp = timestamp;
        this.payload = new HashMap<>(payload);
    }

    public EventType getType() {
        return type;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public Map<String, Object> getPayload() {
        return Collections.unmodifiableMap(payload);
    }

    @SuppressWarnings("unchecked")
    public <T> T get(String key) {
        return (T) payload.get(key);
    }

    public boolean has(String key) {
        return payload.containsKey(key);
    }

    @Override
    public String toString() {
        return String.format("Event{type=%s, time=%d, payload=%s}", type, timestamp, payload);
    }
}
