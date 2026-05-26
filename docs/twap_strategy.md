# TWAP Strategy

## Overview

The TWAP (Time-Weighted Average Price) strategy divides a parent order into equal time slices and submits child orders at regular intervals. The goal is to achieve an average execution price close to the time-weighted average market price over the execution horizon.

## Slice Calculation

### Base Quantity
```
remaining_quantity = target_quantity - total_filled
remaining_intervals = total_slices - completed_slices
base_qty = remaining_quantity / remaining_intervals
```

### Participation Adjustment
```
volume_per_interval = market_volume_per_min × interval_minutes
max_by_participation = volume_per_interval × participation_cap
adjusted_qty = min(base_qty, max_by_participation)
```

The participation cap ensures the strategy does not consume more than a specified percentage of market volume, which would cause adverse price impact.

## Multi-Venue Routing

Each TWAP slice is distributed across configured venues based on routing weights:

| Parameter | Description |
|-----------|-------------|
| `weight` | Proportion of slice quantity allocated to this venue |
| `latency_ms` | Expected round-trip time for venue communication |

Example with a 2,000-share slice:
- NYSE (weight=0.50): 1,000 shares
- NASDAQ (weight=0.35): 700 shares
- BATS (weight=0.15): 300 shares

Rounding is handled by allocating the remainder to the last venue to ensure no quantity is lost.

## Market Data Reactivity

The strategy monitors market data events and adjusts behavior:

### Volume Changes
- If market volume increases significantly, the strategy can submit larger slices (up to the participation cap)
- If volume decreases, slices may shrink to avoid excessive market impact

### Price Movement
- The strategy uses the current mid-price for limit order pricing
- Spread widening may indicate reduced liquidity

## End-of-Day Acceleration

When the elapsed time exceeds 90% of the horizon and more than 10% of the order remains unfilled, the strategy switches to aggressive mode:

- Participation cap is temporarily increased (typically 2x)
- Slice sizes are enlarged to accelerate completion
- The goal is to ensure the order completes before market close

### Aggressive Mode Parameters
```
aggressive_participation = participation_cap × 2.0
aggressive_slice = max(normal_slice, remaining / (remaining_slices / 3))
```

## Pause/Resume

The strategy can be paused during:
- Client modification requests (while cancels are in-flight)
- Client cancel requests
- System-level halt conditions

When paused, strategy timer events are ignored. On resume, the strategy recalculates remaining slices based on current position and time remaining.

## Configuration Parameters

| Parameter | Description | Example |
|-----------|-------------|---------|
| `horizon` | Total execution window | `2h`, `3h30m` |
| `interval` | Time between slices | `5min`, `6min` |
| `participation_cap` | Max fraction of market volume | `0.12` (12%) |
| `target_quantity` | Total quantity to execute | `50000` |
