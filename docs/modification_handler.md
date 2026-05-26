# Modification Handler

## Overview

The `ModificationHandler` manages the lifecycle of client modification requests. A modification changes the target quantity of a parent order mid-execution. This is a complex operation because child orders may be in-flight at venues when the modification arrives.

## State Machine

```
┌──────┐  client_modify   ┌────────────┐  all cancels   ┌────────────┐
│ IDLE │────────────────►  │ CANCELLING │───resolved────► │ EVALUATING │
└──────┘                   └────────────┘                └─────┬──────┘
   ▲                                                           │
   │                                                    ┌──────┴──────┐
   │                                                    │             │
   │   ┌───────────┐                             ┌──────┴──┐  ┌───────┴──┐
   └───│ ACCEPTING │◄────── position < target ───│evaluate │  │ position │
   │   └───────────┘                             └─────────┘  │ > target │
   │                                                          └────┬─────┘
   │   ┌───────────┐                                               │
   └───│ REJECTING │◄──────────────────────────────────────────────┘
       └───────────┘
```

### States

| State | Description |
|-------|-------------|
| `IDLE` | No modification in progress |
| `CANCELLING` | Cancel requests sent to all outstanding children; waiting for all to resolve |
| `EVALUATING` | All cancels resolved; comparing current position against new target |
| `ACCEPTING` | Modification accepted; updating parent order parameters |
| `REJECTING` | Modification rejected; notifying client |
| `ROLLING_BACK` | Undoing changes after a failed acceptance (rare edge case) |

## Workflow

### Reduction (new target < current target)

1. Client sends modification request (e.g., reduce from 75,000 to 60,000)
2. Handler snapshots current filled position
3. Handler sends cancel requests for ALL outstanding child orders
4. Handler waits for all cancel responses (either cancel-ack or fill)
5. Handler evaluates: is current filled position ≤ new target?
   - **Yes** → Accept modification, update target, resume strategy
   - **No** → Reject modification, notify client of over-trade

### Increase (new target > current target)

1. Client sends modification request (e.g., increase from 40,000 to 55,000)
2. No cancellation needed — existing orders can continue
3. Handler immediately accepts and updates target
4. Strategy recalculates remaining slices with new target

## Invariants

- **Position must never exceed target** — If fills during cancellation push position past the new target, the modification MUST be rejected
- **All cancels must resolve before evaluation** — The system must not evaluate the modification until every outstanding cancel request has received either a cancel-ack or a fill
- **Position tracker must reflect all fills** — Every fill received during cancellation must be recorded in the position tracker, regardless of whether it arrived as a regular fill or during a cancel race

## Known Considerations

The modification lifecycle involves several concurrent scenarios that require careful handling:

- **Fills can arrive instead of cancel-acks (race condition)**: When a cancel request is sent to a venue, the venue may have already matched the order. In this case, a fill report arrives instead of a cancel-ack. The system handles this by counting the fill toward position and decrementing the pending cancel counter.

- **Network reordering may deliver cancel-ack before a concurrent fill for the same order**: Due to network topology or message queue ordering, it is possible for a venue to process a fill and then a cancel, but the cancel-ack arrives at our system before the fill report. This creates a window where we believe the order is cancelled but a fill for it is still in transit.

- **Client may send multiple modifications in rapid succession**: If a trader changes their mind quickly or if automated systems generate multiple modification requests, the handler could receive a new modification while still processing a previous one. The behavior in this scenario depends on the current state of the handler.

- **Venue may never respond to cancel request (network partition)**: In cases of network failure or venue outage, a cancel request may never receive a response. The system's behavior in this situation determines how long the modification lifecycle can remain in the CANCELLING state.

## Open Questions

- Should we queue or reject a modification that arrives during an active cancellation?
- What timeout value is appropriate for venue cancel responses?
- How should we handle position drift between modification request and evaluation?
- Should the system support partial modification acceptance (accepting a target between current position and requested target)?
