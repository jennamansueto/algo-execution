# Order State Machine

## States

| State | Description | Terminal? |
|-------|-------------|-----------|
| `INITIALIZED` | Created in memory, not yet sent to venue | No |
| `SUBMITTED` | Sent to venue, awaiting acknowledgement | No |
| `ACCEPTED` | Venue acknowledged, order is resting on book | No |
| `PARTIALLY_FILLED` | Some quantity has been executed | No |
| `FILLED` | Full quantity executed | Yes |
| `PENDING_CANCEL` | Cancel request sent to venue, awaiting response | No |
| `PENDING_MODIFY` | Modify request sent to venue, awaiting response | No |
| `CANCELED` | Successfully cancelled by venue | Yes |
| `REJECTED` | Venue rejected the order | Yes |
| `EXPIRED` | Time limit reached without fill | Yes |

## State Transition Diagram

```
                    ┌─────────────┐
                    │ INITIALIZED │
                    └──────┬──────┘
                           │
                           ▼
                    ┌─────────────┐
              ┌─────│  SUBMITTED  │─────┐
              │     └──────┬──────┘     │
              │            │            │
              ▼            ▼            ▼
        ┌──────────┐ ┌──────────┐ ┌──────────┐
        │ REJECTED │ │ ACCEPTED │ │  FILLED  │
        └──────────┘ └────┬─────┘ └──────────┘
                          │
               ┌──────────┼──────────┐
               │          │          │
               ▼          ▼          ▼
        ┌────────────┐ ┌────────┐ ┌───────────────┐
        │PENDING_CNCL│ │ FILLED │ │PARTIALLY_FILLED│
        └─────┬──────┘ └────────┘ └───────┬────────┘
              │                           │
     ┌────────┼────────┐        ┌─────────┼──────────┐
     │        │        │        │         │          │
     ▼        ▼        ▼        ▼         ▼          ▼
┌────────┐┌──────┐┌─────────┐┌──────┐┌────────────┐┌───────────────┐
│CANCELED││FILLED││PART_FILL││FILLED││PENDING_CNCL││PENDING_MODIFY │
└────────┘└──────┘└─────────┘└──────┘└────────────┘└───────────────┘
```

## Valid Transitions

| From State | Allowed Transitions |
|------------|-------------------|
| `INITIALIZED` | `SUBMITTED` |
| `SUBMITTED` | `ACCEPTED`, `REJECTED`, `FILLED` |
| `ACCEPTED` | `PARTIALLY_FILLED`, `FILLED`, `PENDING_CANCEL`, `PENDING_MODIFY`, `EXPIRED` |
| `PARTIALLY_FILLED` | `PARTIALLY_FILLED`, `FILLED`, `PENDING_CANCEL`, `PENDING_MODIFY` |
| `PENDING_CANCEL` | `CANCELED`, `FILLED`, `PARTIALLY_FILLED` |
| `PENDING_MODIFY` | `ACCEPTED`, `REJECTED`, `FILLED`, `PARTIALLY_FILLED` |
| `FILLED` | *(terminal — no transitions)* |
| `CANCELED` | *(terminal — no transitions)* |
| `REJECTED` | *(terminal — no transitions)* |
| `EXPIRED` | *(terminal — no transitions)* |

## Race Condition Transitions

These transitions are explicitly supported to handle real-world race conditions:

- **`PENDING_CANCEL → FILLED`**: The venue processed and filled our order before receiving our cancel request. The fill must be honored and counted toward position.

- **`PENDING_CANCEL → PARTIALLY_FILLED`**: A partial fill arrived while a cancel was in-flight. The partial fill quantity is added to position, and we continue waiting for the cancel resolution.

- **`PENDING_MODIFY → FILLED`**: The venue filled the order before processing our modification request. The original order parameters apply to the fill.

## FIX Protocol Mapping

| Internal State | FIX OrdStatus (Tag 39) |
|----------------|----------------------|
| INITIALIZED | — |
| SUBMITTED | `A` (Pending New) |
| ACCEPTED | `0` (New) |
| PARTIALLY_FILLED | `1` (Partially Filled) |
| FILLED | `2` (Filled) |
| PENDING_CANCEL | `6` (Pending Cancel) |
| PENDING_MODIFY | `E` (Pending Replace) |
| CANCELED | `4` (Canceled) |
| REJECTED | `8` (Rejected) |
| EXPIRED | `C` (Expired) |

## Invalid Transition Handling

Any attempt to transition to a state not in the allowed set throws `InvalidStateTransitionException`. This is a hard failure — the system should never silently ignore an invalid transition, as it likely indicates a logic error or an unexpected venue response sequence.

All transitions are logged with timestamps for audit trail purposes.
