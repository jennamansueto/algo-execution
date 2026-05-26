# Venue Integration

## Overview

The execution engine communicates with trading venues through the `VenueGateway` interface. In production, each gateway would maintain a FIX (Financial Information eXchange) session with the venue. In simulation, `SimulatedVenue` provides deterministic responses driven by test scenarios.

## Supported Venues

### Equity Venues
| Venue | Typical Latency | Notes |
|-------|----------------|-------|
| NYSE | 5-8ms | Primary listing exchange, highest liquidity for listed names |
| NASDAQ | 3-5ms | Electronic exchange, strong in tech names |
| BATS | 2-3ms | Low-latency venue, aggressive pricing |

### FX Venues
| Venue | Typical Latency | Notes |
|-------|----------------|-------|
| EBS | 3ms | Primary interbank platform for major pairs |
| Reuters | 5ms | Broad dealer network |
| Currenex | 4ms | Institutional ECN |

## Message Types

### Outbound (Engine → Venue)

| Message | FIX MsgType | Description |
|---------|-------------|-------------|
| New Order | `D` (NewOrderSingle) | Submit a new child order |
| Cancel Request | `F` (OrderCancelRequest) | Request cancellation of a resting order |
| Modify Request | `G` (OrderCancelReplaceRequest) | Request modification of order parameters |

### Inbound (Venue → Engine)

| Message | FIX MsgType | Description |
|---------|-------------|-------------|
| Execution Report | `8` (ExecutionReport) | Fill, partial fill, or status update |
| Cancel Ack | `8` (ExecType=Canceled) | Confirmation of successful cancellation |
| Reject | `8` (ExecType=Rejected) | Order rejected by venue |
| Timeout | *(synthetic)* | Generated internally when venue fails to respond |

## Response Handling

### Fill (EXECUTION_REPORT)
1. Update child order state (PARTIALLY_FILLED or FILLED)
2. Record fill in position tracker
3. Check if position is complete
4. If during modification cancellation, route to ModificationHandler

### Cancel Acknowledgement (CANCEL_ACK)
1. Update child order state to CANCELED
2. If cumulative quantity reported, record any unreported fills
3. If during modification, decrement pending cancel counter
4. If during full cancel, check if all cancels are resolved

### Rejection (REJECT)
1. Update child order state to REJECTED
2. Log rejection reason
3. If remaining quantity exists, strategy may retry with adjusted parameters
4. Common rejection reasons:
   - `PRICE_PROTECTION_BREACH` — limit price outside acceptable bands
   - `INSUFFICIENT_LIQUIDITY` — venue cannot accept order size
   - `MARKET_CLOSED` — venue is not accepting orders

### Timeout
1. Generated when no response received within expected window
2. System should treat the order as potentially still active
3. Manual intervention may be required for reconciliation

## Error Codes

| Code | Description | Recovery |
|------|-------------|----------|
| `PRICE_PROTECTION_BREACH` | Limit price too far from NBBO | Retry with adjusted price |
| `INSUFFICIENT_LIQUIDITY` | Order size exceeds venue capacity | Split across venues or reduce size |
| `DUPLICATE_ORDER_ID` | Order ID already exists at venue | Generate new ID and retry |
| `MARKET_CLOSED` | Trading session ended | Wait for next session or cancel |
| `INTERNAL_ERROR` | Venue-side system failure | Retry after backoff |

## Latency Considerations

Venue latency affects race condition probability:
- **Low latency (2-3ms)**: Cancel requests more likely to arrive before fill
- **High latency (7-8ms)**: Greater chance of fill-before-cancel race
- **Network jitter**: Can reorder cancel-ack and fill messages for the same order

The system must handle all message orderings correctly regardless of latency characteristics.
