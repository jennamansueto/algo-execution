# System Overview

## Architecture

The Cantor Algorithmic Execution Engine is a multi-asset execution platform designed for institutional order management. It supports TWAP (Time-Weighted Average Price) strategies with deterministic simulation capabilities for testing and validation.

### Component Topology

```
┌─────────────────────────────────────────────────────────┐
│                    Client Layer                         │
│  ClientInstruction / ClientModification                 │
└──────────────┬──────────────────────────┬───────────────┘
               │                          │
               ▼                          ▼
┌──────────────────────┐    ┌─────────────────────────────┐
│   ExecutionEngine    │◄──►│   ModificationHandler       │
│   (Orchestrator)     │    │   (Modify Lifecycle)        │
└──────┬───────────────┘    └─────────────────────────────┘
       │
       ├──────────────────────────────┐
       ▼                              ▼
┌──────────────────┐    ┌─────────────────────────────────┐
│   TwapStrategy   │    │      PositionTracker            │
│   (Slice Logic)  │    │   (Fill Aggregation)            │
└──────┬───────────┘    └─────────────────────────────────┘
       │
       ▼
┌──────────────────────────────────────────────────────────┐
│                    VenueRouter                           │
│  ┌────────┐  ┌────────┐  ┌────────┐                    │
│  │  NYSE  │  │ NASDAQ │  │  BATS  │  ...               │
│  └────────┘  └────────┘  └────────┘                    │
└──────────────────────────────────────────────────────────┘
```

### Core Components

| Component | Package | Responsibility |
|-----------|---------|---------------|
| VirtualClock | `core` | Deterministic time simulation |
| EventLoop | `core` | Priority-queue event processing |
| ExecutionEngine | `execution` | Top-level orchestration |
| TwapStrategy | `execution` | TWAP slice calculation and scheduling |
| ModificationHandler | `execution` | Client modification lifecycle |
| PositionTracker | `position` | Fill aggregation and invariant checking |
| VenueRouter | `venue` | Multi-venue order distribution |
| OrderStateMachine | `orders` | Child order state transitions |

## Tech Stack

- **Language:** Java 17+
- **Build:** Gradle (Kotlin DSL)
- **Testing:** JUnit 5 + custom BDT framework (YAML-driven)
- **YAML Parsing:** SnakeYAML
- **Logging:** SLF4J + Logback

The core system is self-contained with no external framework dependencies. This mirrors the design philosophy of building a trading stack from scratch for maximum control over latency and determinism.

## Multi-Asset Support

The engine supports multiple asset classes through the `Instrument` model:
- **Equities** — Standard lot sizes (100), tick sizes (0.01), NYSE/NASDAQ/BATS venues
- **FX** — Large notional sizes (1M+), pip-based pricing, EBS/Reuters/Currenex venues
- **Futures** — Contract-based sizing (planned)

## Event-Driven Architecture

All components communicate through the `EventLoop`, which provides:
- Deterministic ordering (timestamp + sequence number)
- Synchronous processing (no threading concerns in simulation)
- Full reproducibility across test runs

Events are typed via `EventType` enum and carry arbitrary payloads for flexibility.

## Testing Philosophy

The BDT (Behavior-Driven Test) framework uses YAML scenarios that describe:
1. Initial system state (instrument, parent order, venues, execution progress)
2. Sequenced steps (actions, venue responses)
3. Assertions at each step (state checks, position verification)

This approach enables:
- Complex multi-step scenarios without Java boilerplate
- Readable test cases for non-developers
- Deterministic replay of race conditions and edge cases
