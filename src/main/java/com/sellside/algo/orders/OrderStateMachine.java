package com.sellside.algo.orders;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;

import static com.sellside.algo.orders.OrderStatus.*;
import static java.util.Map.entry;

/**
 * Strict finite state machine for child order lifecycle.
 * Invalid transitions throw InvalidStateTransitionException.
 *
 * Critical transitions that represent race conditions:
 *   PENDING_CANCEL -> FILLED      (venue filled before processing our cancel)
 *   PENDING_CANCEL -> PARTIALLY_FILLED  (partial fill during cancel)
 *   PENDING_MODIFY -> FILLED      (venue filled before processing our modify)
 */
public class OrderStateMachine {

    private static final Logger log = LoggerFactory.getLogger(OrderStateMachine.class);

    private static final Map<OrderStatus, Set<OrderStatus>> VALID_TRANSITIONS = Map.ofEntries(
            entry(INITIALIZED, Set.of(SUBMITTED)),
            entry(SUBMITTED, Set.of(ACCEPTED, REJECTED, FILLED)),
            entry(ACCEPTED, Set.of(PARTIALLY_FILLED, FILLED, PENDING_CANCEL, PENDING_MODIFY, EXPIRED, REJECTED)),
            entry(PARTIALLY_FILLED, Set.of(PARTIALLY_FILLED, FILLED, PENDING_CANCEL, PENDING_MODIFY)),
            entry(PENDING_CANCEL, Set.of(CANCELED, FILLED, PARTIALLY_FILLED)),
            entry(PENDING_MODIFY, Set.of(ACCEPTED, REJECTED, FILLED, PARTIALLY_FILLED)),
            entry(FILLED, Set.of()),
            entry(CANCELED, Set.of()),
            entry(REJECTED, Set.of()),
            entry(EXPIRED, Set.of())
    );

    private OrderStatus currentStatus;
    private final List<StatusTransition> history;

    public OrderStateMachine() {
        this.currentStatus = INITIALIZED;
        this.history = new ArrayList<>();
    }

    public OrderStateMachine(OrderStatus initialStatus) {
        this.currentStatus = initialStatus;
        this.history = new ArrayList<>();
    }

    public void transition(OrderStatus newStatus) {
        if (!canTransitionTo(newStatus)) {
            throw new InvalidStateTransitionException(currentStatus, newStatus);
        }
        OrderStatus previous = currentStatus;
        currentStatus = newStatus;
        history.add(new StatusTransition(previous, newStatus, System.nanoTime()));
        log.debug("State transition: {} -> {}", previous, newStatus);
    }

    public boolean canTransitionTo(OrderStatus target) {
        Set<OrderStatus> allowed = VALID_TRANSITIONS.get(currentStatus);
        return allowed != null && allowed.contains(target);
    }

    public OrderStatus getCurrentStatus() {
        return currentStatus;
    }

    public boolean isTerminal() {
        return currentStatus.isTerminal();
    }

    public boolean isInFlight() {
        return currentStatus.isInFlight();
    }

    public List<StatusTransition> getHistory() {
        return Collections.unmodifiableList(history);
    }

    public record StatusTransition(OrderStatus from, OrderStatus to, long timestampNanos) {}
}
