# CLAUDE.md

## Project Overview
Online poker platform — cash game style with configurable blinds and starting chips.
Currently in Phase 1a (game engine core). See phase prompt files for detailed specs.

## Tech Stack
- Java 25 LTS, Quarkus, Maven
- JUnit 5 + AssertJ for testing
- React frontend (later phases)
- SQLite (dev) → Aurora PostgreSQL (prod) for persistence (later phases)

## Git Workflow
- Solo developer — push directly to `main`.
- Commit frequently with clear, descriptive messages.
- Use conventional-ish prefixes: `feat:`, `fix:`, `test:`, `refactor:`, `docs:`.

## Package Structure
```
com.poker.engine.card      → Card, Deck, Rank, Suit
com.poker.engine.eval      → HandRank, HandResult, HandEvaluator
com.poker.engine.game      → GameVariant, TexasHoldemVariant, Player, Pot,
                              BettingRound, PlayerAction, GameSession,
                              GameConfig, GameStateView
```
Future phases will add:
```
com.poker.server.ws        → WebSocket endpoints
com.poker.server.rest      → REST API (lobby, auth, scoreboard)
com.poker.server.model     → JPA/Panache entities
com.poker.server.repo      → Repository classes
```

## Code Style
- Standard Java conventions.
- Use Java 25 features: records, sealed interfaces, pattern matching,
  flexible constructor bodies, unnamed variables (`_`) where appropriate.
- No Lombok, no Guava — keep dependencies minimal.
- Clean, well-documented code. Javadoc on public API; inline comments only
  when the *why* isn't obvious from the code.
- Keep layers decoupled — game engine has zero framework dependencies.

## Testing
- All randomness must be seedable (pass `Random` or seed to constructors).
- Tests live in matching packages under `src/test/java`.
- Run `mvn test` after each logical change.
- High coverage priority: HandEvaluator, Pot (side pot logic), BettingRound.

## Build & Run
- Build: `./mvnw clean compile`
- Test: `./mvnw test`
- Dev mode (later phases): `./mvnw quarkus:dev`