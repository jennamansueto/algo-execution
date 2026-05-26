# Cantor Algorithmic Execution Engine

Multi-asset algorithmic execution platform supporting TWAP/VWAP strategies
across multiple venues with deterministic behavior-driven testing.

## Building
```
./gradlew build
```

## Running Tests
```
./gradlew test
```

## Architecture
See `docs/system_overview.md` for full architecture documentation.

## Test Scenarios
Behavior-driven tests are located in `src/test/resources/scenarios/`.
Each YAML file defines a complete execution scenario with assertions.
