# CLAUDE.md

## Project Overview
Online poker platform — cash game style with configurable blinds and starting chips.
Phase 1b complete — WebSocket + React UI is implemented and working. Next: Phase 2 (persistence).

## Tech Stack
- **Backend**: Java 25 LTS, Quarkus (WebSockets Next + REST Jackson), Maven
- **Frontend**: React 18+, TypeScript, Vite
- **Testing**: JUnit 5 + AssertJ (backend)
- **Persistence**: In-memory for now. SQLite (dev) → Aurora PostgreSQL (prod) in later phases.

## Git Workflow
- Solo developer — push directly to `main`.
- Commit frequently with clear, descriptive messages.
- Use conventional-ish prefixes: `feat:`, `fix:`, `test:`, `refactor:`, `docs:`.

## Project Structure
```
poker-server/
├── src/main/java/...          (Quarkus backend)
├── src/main/resources/...
├── frontend/                   (React app — separate Vite project)
│   ├── src/
│   │   ├── components/        (Lobby, PokerTable, PlayerSeat, CardDisplay, etc.)
│   │   ├── hooks/             (useWebSocket)
│   │   ├── types/             (game.ts — shared type definitions)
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
com.poker.server.rest      → LobbyResource
com.poker.server.room      → GameRoom, RoomManager
```
Future phases will add:
```
com.poker.server.model     → JPA/Panache entities
com.poker.server.repo      → Repository classes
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
  beyond the JSON message protocol.

## Testing
- All randomness must be seedable (pass `Random` or seed to constructors).
- Backend tests live in matching packages under `src/test/java`.
- Run `mvn test` after each logical change.
- High coverage priority: HandEvaluator, Pot (side pot logic), BettingRound.
- Frontend: manual multi-tab testing for now (open 2–3 tabs with different
  usernames).

## Build & Run
Two terminals for local development:
1. **Backend**: `mvn quarkus:dev` (runs on port 8080)
2. **Frontend**: `cd frontend && npm run dev` (Vite on port 5173)

Vite proxies `/api/*` and `/ws/*` to Quarkus — open `http://localhost:5173`.

Other commands:
- Backend build: `JAVA_HOME="C:/Program Files/Java/jdk-25" ./mvnw clean compile`
- Backend test: `JAVA_HOME="C:/Program Files/Java/jdk-25" ./mvnw test`
- Frontend install: `cd frontend && npm install`
- Frontend build: `cd frontend && npm run build`

## WebSocket Protocol
All communication is JSON over WebSocket at `/ws/game/{roomId}/{playerName}`.
- Client sends: `ACTION` (fold/check/call/raise/all-in), `START_HAND`
- Server sends: `GAME_STATE` (personalized per player), `ERROR`, `HAND_RESULT`,
  `PLAYER_JOINED`, `PLAYER_LEFT`
- Server is single source of truth — client only renders what server sends.
  Never trust the client for game logic.