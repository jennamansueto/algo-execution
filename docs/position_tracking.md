# Position Tracking

## Overview

The `PositionTracker` maintains an accurate, real-time view of execution progress across all child orders and venues. It is the single source of truth for how much of the parent order has been filled.

## Invariants

1. **Aggregate Consistency**: `totalFilled` must always equal the sum of all recorded fill quantities across all child orders. No fill should be counted twice, and no fill should be missed.

2. **Target Bound**: `totalFilled` must never exceed `parentOrder.targetQuantity` without triggering an over-trade alert. An over-trade condition (filled > target) requires immediate notification to risk management.

3. **Per-Venue Accuracy**: The per-venue breakdown (`filledPerVenue`) must accurately reflect fills attributable to each venue. This is used for execution quality reporting and venue performance analysis.

4. **VWAP Correctness**: The volume-weighted average price must be calculated as:
   ```
   VWAP = Σ(fill_qty_i × fill_price_i) / Σ(fill_qty_i)
   ```

## Per-Venue Breakdown

The tracker maintains two parallel maps:
- `filledPerVenue`: Maps venue ID to total filled quantity at that venue
- `filledPerChild`: Maps child order ID to filled quantity for that specific order

This dual tracking enables:
- Venue performance comparison
- Detection of concentration risk (too much fill at one venue)
- Reconciliation between child-level and venue-level aggregates

## Over-Trade Detection

An over-trade occurs when `totalFilled > targetQuantity`. This can happen in several scenarios:

1. **During modification**: Fills arrive during the cancellation window that push position past the new (reduced) target
2. **Venue race**: Multiple venues fill simultaneously, and the aggregate exceeds the remaining quantity
3. **Late fills**: Fills arrive for orders that were believed to be cancelled

When an over-trade is detected, the tracker:
- Logs a warning with the excess quantity
- Sets the `overTraded` flag on position snapshots
- Continues tracking normally (does not reject fills)

## Position Snapshots

The `PositionSnapshot` provides an immutable view of position state at a point in time. Snapshots are used during modification evaluation to ensure consistent reads while the system continues processing events.

Snapshot contents:
- `totalFilled`: Aggregate filled quantity
- `targetQuantity`: Current target
- `remaining`: `target - filled`
- `filledPerVenue`: Per-venue breakdown
- `filledPerChild`: Per-child breakdown
- `vwap`: Current volume-weighted average price
- `overTraded`: Whether position exceeds target
- `isComplete`: Whether position meets or exceeds target

## Partial Fill Handling

Partial fills for the same child order are accumulated correctly:
- Each partial fill adds its quantity to both `filledPerChild[orderId]` and `filledPerVenue[venueId]`
- The VWAP calculation incorporates each partial fill at its specific price
- The child order's `filledQuantity` is updated independently by the order itself
