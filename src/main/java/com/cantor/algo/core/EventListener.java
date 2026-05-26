package com.cantor.algo.core;

@FunctionalInterface
public interface EventListener {
    void onEvent(Event event);
}
