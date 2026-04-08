# CLAUDE.md

## Project Overview
Online poker platform — cash game style with configurable blinds and starting chips.
Currently in Phase 3 (Omaha variants). See phase prompt files for specs.

Supported game variants:
- Texas Hold'em (no-limit)
- Omaha / Omaha 5 / Omaha 6 (pot-limit, high only)
- Omaha Hi-Lo / Omaha 5 Hi-Lo / Omaha 6 Hi-Lo (pot-limit, hi-lo split)

## Tech Stack
- **Backend**: Java 25 LTS, Quarkus (WebSockets Next, REST Jackson, Hibernate ORM
  Panache, Security JPA, Flyway), Maven
- **Frontend**: React 18+, TypeScript, Vite
- **Database**: SQLite (dev/test), Aurora PostgreSQL (prod)
- **Testing**: JUnit 5 + AssertJ (backend)

## Git Workflow
- Solo developer — push directly to `main`.
- Commit frequently with clear, descriptive messages.
- Use conventional-ish prefixes: `feat:`, `fix:`, `test:`, `refactor:`, `docs:`.

## Project Structure
```
poker-server/
├── src/main/java/...
├── src/main/resources/
│   ├── application.properties
│   └── db/migration/
├── frontend/
│   ├── src/
│   │   ├── components/
│   │   ├── hooks/
│   │   ├── types/
│   │   ├── App.tsx
│   │   └── main.tsx
│   ├── package.json
│   └── vite.config.ts
├── pom.xml
└── CLAUDE.md
```

## Package Structure (Java)
```
com.poker.engine.card      → Card, Deck, Rank, Suit
com.poker.engine.eval      → HandRank, HandResult, HandEvaluator,
                              OmahaHandEvaluator, LowHandResult
com.poker.engine.game      → GameVariant, TexasHoldemVariant, OmahaVariant,
                              VariantRegistry, BettingStructure,
                              Player, Pot, HiLoPotResolver, BettingRound,
                              PlayerAction, GameSession, GameConfig,
                              GameStateView, RaiseBounds
com.poker.server.ws        → PokerWebSocket, InboundMessage, OutboundMessage
com.poker.server.rest      → LobbyResource, AuthResource, AdminResource,
                              ScoreboardResource
com.poker.server.room      → GameRoom, RoomManager
com.poker.server.auth      → CustomIdentityProvider
com.poker.server.model     → PlayerAccount, InviteCode, GameRecord,
                              PlayerGameResult, HandHistory
com.poker.server.repo      → PlayerAccountRepository, InviteCodeRepository,
                              GameRecordRepository, PlayerGameResultRepository,
                              HandHistoryRepository
```

## Code Style
- **Java**: Standard Java conventions. Use Java 25 features: records, sealed
  interfaces, pattern matching, flexible constructor bodies, unnamed variables
  (`_`) where appropriate. No Lombok, no Guava — keep dependencies minimal.
- **TypeScript**: Strict mode. Use interfaces for data shapes, type unions for
  message protocols. No `any`.
- **CSS**: Plain CSS or CSS modules. No UI framework. Dark green poker table
  aesthetic.
- Clean, well-documented code. Javadoc on public API; inline comments only
  when the *why* isn't obvious from the code.
- Keep layers decoupled — game engine has zero framework dependencies.

## Architecture Principles
- Game engine is the source of truth during active play — NEVER read from DB
  during gameplay.
- Persistence is write-behind: persist results AFTER each hand completes.
- Flyway owns the schema — set `hibernate-orm.database.generation=none` in
  all profiles.
- UUIDs are generated in Java (not database-side) for SQLite compatibility.
- Auth uses session cookies — WebSocket identity comes from the session.
- GameVariant is a strategy pattern. All variant-specific logic (hole card
  count, hand evaluation, hi-lo, betting structure) lives in the variant
  implementation. GameSession, BettingRound, and the server layer are
  variant-agnostic.

## Critical Omaha Rules
- Players MUST use **exactly 2** hole cards and **exactly 3** community cards.
  This is NOT "best 5 of N" like Hold'em.
- Hi-Lo: low hand must have all 5 cards ranked ≤ 8, no pairs. Aces count as
  low. Straights and flushes do NOT disqualify a low hand.
- Hi-Lo: player can use different hole cards for high and low hands.
- Pot-limit: max raise = pot size after calling. Not no-limit.

## Auth & Roles
- **ADMIN**: Full access. Generate invite codes, manage players, admin panel.
- **PLAYER**: Standard access. Join/create games, view scoreboard.
  Registers using an invite code from admin.

## Testing
- All randomness must be seedable (pass `Random` or seed to constructors).
- Backend tests in matching packages under `src/test/java`.
- Run `mvn test` after each logical change.
- High coverage priority: HandEvaluator, OmahaHandEvaluator, LowHandResult,
  HiLoPotResolver, Pot (side pot logic), BettingRound (pot-limit).
- Frontend: manual multi-tab testing.

## Build & Run
Two terminals for local development:
1. **Backend**: `mvn quarkus:dev` (port 8080)
2. **Frontend**: `cd frontend && npm run dev` (Vite on port 5173)

Vite proxies `/api/*` and `/ws/*` to Quarkus — open `http://localhost:5173`.

Other commands:
- Backend build: `mvn clean compile`
- Backend test: `mvn test`
- Frontend install: `cd frontend && npm install`
- Frontend build: `cd frontend && npm run build`
- Database reset (dev): delete `poker-dev.db` and restart Quarkus

## WebSocket Protocol
JSON over WebSocket at `/ws/game/{roomId}`. Identity from session cookie.
- Client sends: `ACTION` (fold/check/call/raise/all-in), `START_HAND`
- Server sends: `GAME_STATE` (personalized), `ERROR`, `HAND_RESULT`,
  `PLAYER_JOINED`, `PLAYER_LEFT`
- `GAME_STATE` includes `raiseBounds` (min/max) when RAISE is valid
- `HAND_RESULT` includes `highWinners` and `lowWinners` (Hi-Lo games)

## REST API Summary
- `POST /api/auth/login` — login
- `POST /api/auth/register` — register with invite code
- `POST /api/auth/logout` — end session
- `GET  /api/auth/me` — current user info
- `POST /api/lobby/create` — create room (includes variant selection)
- `GET  /api/lobby/rooms` — list active rooms
- `POST /api/admin/invite-codes/generate` — generate codes (ADMIN)
- `GET  /api/admin/invite-codes` — list codes (ADMIN)
- `GET  /api/admin/players` — list players (ADMIN)
- `GET  /api/scoreboard` — leaderboard
- `GET  /api/scoreboard/games` — game history

## Available Variants
| Key              | Hole cards | Betting   | Hi-Lo | Max players |
|------------------|------------|-----------|-------|-------------|
| TEXAS_HOLDEM     | 2          | No-limit  | No    | 10          |
| OMAHA            | 4          | Pot-limit | No    | 10          |
| OMAHA_5          | 5          | Pot-limit | No    | 8           |
| OMAHA_6          | 6          | Pot-limit | No    | 7           |
| OMAHA_HILO       | 4          | Pot-limit | Yes   | 10          |
| OMAHA_5_HILO     | 5          | Pot-limit | Yes   | 8           |
| OMAHA_6_HILO     | 6          | Pot-limit | Yes   | 7           |