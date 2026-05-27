package com.sellside.algo.core;

@FunctionalInterface
public interface EventListener {
    void onEvent(Event event);
}
