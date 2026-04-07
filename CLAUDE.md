# CLAUDE.md

## Project Overview
Online poker platform — cash game style with configurable blinds and starting chips.
Currently in Phase 2 (persistence + authentication). See phase prompt files for specs.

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
│   └── db/migration/             (Flyway SQL migrations)
├── frontend/
│   ├── src/
│   │   ├── components/           (Lobby, PokerTable, LoginPage, RegisterPage,
│   │   │                          AdminPanel, Scoreboard, etc.)
│   │   ├── hooks/                (useWebSocket, useAuth)
│   │   ├── types/                (game.ts)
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
com.poker.engine.eval      → HandRank, HandResult, HandEvaluator
com.poker.engine.game      → GameVariant, TexasHoldemVariant, Player, Pot,
                              BettingRound, PlayerAction, GameSession,
                              GameConfig, GameStateView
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
  Server layer depends on engine. Frontend depends on nothing backend-specific
  beyond the JSON message and REST protocols.

## Architecture Principles
- Game engine is the source of truth during active play — NEVER read from DB
  during gameplay.
- Persistence is write-behind: persist results AFTER each hand completes.
- Flyway owns the schema — set `hibernate-orm.database.generation=none` in
  all profiles.
- UUIDs are generated in Java (not database-side) for SQLite compatibility.
- Auth uses session cookies — WebSocket identity comes from the session, not
  URL parameters.

## Auth & Roles
- **ADMIN**: Full access. Can generate invite codes, manage players, admin panel.
  First admin account is seeded via Flyway migration.
- **PLAYER**: Standard access. Can join/create games, view scoreboard.
  Registers using an invite code from admin.

## Testing
- All randomness must be seedable (pass `Random` or seed to constructors).
- Backend tests live in matching packages under `src/test/java`.
- Run `mvn test` after each logical change.
- High coverage priority: HandEvaluator, Pot (side pot logic), BettingRound.
- Frontend: manual multi-tab testing for now.

## Build & Run
Two terminals for local development:
1. **Backend**: `mvn quarkus:dev` (port 8080, auto-runs Flyway migrations)
2. **Frontend**: `cd frontend && npm run dev` (Vite on port 5173)

Vite proxies `/api/*` and `/ws/*` to Quarkus — open `http://localhost:5173`.

Other commands:
- Backend build: `mvn clean compile`
- Backend test: `mvn test`
- Frontend install: `cd frontend && npm install`
- Frontend build: `cd frontend && npm run build`
- Database reset (dev): delete `poker-dev.db` and restart Quarkus

## WebSocket Protocol
All communication is JSON over WebSocket at `/ws/game/{roomId}`.
Player identity comes from the session cookie (no playerName in URL).
- Client sends: `ACTION` (fold/check/call/raise/all-in), `START_HAND`
- Server sends: `GAME_STATE` (personalized per player), `ERROR`, `HAND_RESULT`,
  `PLAYER_JOINED`, `PLAYER_LEFT`
- Server is single source of truth — client only renders what server sends.

## REST API Summary
- `POST /api/auth/login` — login with username/password
- `POST /api/auth/register` — register with invite code
- `POST /api/auth/logout` — end session
- `GET  /api/auth/me` — current user info
- `POST /api/lobby/create` — create game room
- `GET  /api/lobby/rooms` — list active rooms
- `POST /api/admin/invite-codes/generate` — generate invite codes (ADMIN)
- `GET  /api/admin/invite-codes` — list codes (ADMIN)
- `GET  /api/admin/players` — list players (ADMIN)
- `GET  /api/scoreboard` — leaderboard
- `GET  /api/scoreboard/games` — game history