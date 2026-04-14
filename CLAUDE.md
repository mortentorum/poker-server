# CLAUDE.md

See README.md for project structure, API reference, and WebSocket protocol.

## Git Workflow
Solo developer — push directly to `main`. Use prefixes: `feat:`, `fix:`, `test:`, `refactor:`, `docs:`.

## Code Style
- **Java**: Standard conventions. Use Java 25 features: records, sealed interfaces, pattern matching, flexible constructor bodies, unnamed variables (`_`). No Lombok, no Guava.
- **TypeScript**: Strict mode. Interfaces for data shapes, type unions for message protocols. No `any`.
- **CSS**: Plain CSS or CSS modules. No UI framework. Dark green poker table aesthetic.
- Javadoc on public API; inline comments only when the *why* isn't obvious.
- Keep layers decoupled — game engine has zero framework dependencies.

## Architecture Principles
- Game engine is the source of truth during active play — NEVER read from DB during gameplay.
- Persistence is write-behind: persist results AFTER each hand completes.
- Flyway owns the schema — set `hibernate-orm.database.generation=none` in all profiles.
- UUIDs are generated in Java (not database-side) for SQLite compatibility.
- Auth uses session cookies — WebSocket identity comes from the session.
- GameVariant is a strategy pattern. All variant-specific logic lives in the variant implementation. GameSession, BettingRound, and the server layer are variant-agnostic.

## Critical Omaha Rules
- Players MUST use **exactly 2** hole cards and **exactly 3** community cards. NOT "best 5 of N".
- Hi-Lo: low hand requires 5 cards all ranked ≤ 8, no pairs. Aces count low. Straights/flushes do NOT disqualify.
- Hi-Lo: player may use different hole cards for high and low hands.
- Pot-limit: max raise = pot size after calling.

## Auth & Roles
- **ADMIN**: Full access. Generate invite codes, manage players.
- **PLAYER**: Registers with invite code. Join/create games, view scoreboard.

## Testing
- All randomness must be seedable (pass `Random` or seed to constructors).
- Backend tests in matching packages under `src/test/java`.

## Commands
- Backend build: `mvn clean compile`
- Backend test: `mvn test`
- Frontend install: `cd frontend && npm install`
- Frontend build: `cd frontend && npm run build`
- Database reset (dev): delete `poker-dev.db` and restart Quarkus
