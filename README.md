# Poker Server

Online multiplayer poker for small, private groups, with configurable blinds,
starting chips, persistent rooms, invite-based accounts, guest access, chat and
scoreboards.

Supported variants:

- Texas Hold'em (no-limit)
- Omaha, Omaha 5 and Omaha 6 (pot-limit)
- Omaha Hi-Lo, Omaha 5 Hi-Lo and Omaha 6 Hi-Lo (pot-limit)
- Star (pot-limit)
- Dealer's Choice using the variants above

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Backend | Java 25 LTS, Quarkus (WebSockets Next, REST Jackson, Hibernate ORM Panache, Security, Flyway), Maven |
| Frontend | React 18, TypeScript, Vite |
| Testing | JUnit 5 + AssertJ |
| Database | SQLite with Flyway migrations |

---

## Running Locally

Two terminals required.

**Prerequisites**: Java 25 JDK, Node.js 18+ with npm.

### Terminal 1 — backend

On the first run, set a unique initial admin password (minimum 12 characters):

```bash
POKER_ADMIN_PASSWORD='replace-with-a-unique-password' ./mvnw quarkus:dev
```

Quarkus starts on **http://localhost:8080** with live reload.

This creates the initial account with username `admin`. The password is only
used while that account is created and is stored as a BCrypt hash. Later starts
of the same database do not require the variable.

For deployments, provide `POKER_ADMIN_PASSWORD` through the platform's secret
management rather than committing it to a configuration file or image.

### Terminal 2 — frontend

```bash
cd frontend
npm install      # first time only
npm run dev
```

Vite starts on **http://localhost:5173** and proxies `/api/*` and `/ws/*` to Quarkus.

Open http://localhost:5173. Use different browsers to test multiple players.

---

## Other Commands

```bash
# Backend
./mvnw clean compile
./mvnw test
./mvnw package -Dquarkus.package.jar.type=uber-jar

# Frontend
cd frontend && npm run build

# Database reset (dev)
# Delete poker-dev.db and restart Quarkus
```

---

## Database and Deployment

SQLite is the configured database in development, tests and production. The
database file is ignored by Git; deploy it on persistent storage and back it up
separately from the application. A single application instance is the intended
deployment model for the current SQLite and in-memory session design.

The project includes the PostgreSQL JDBC driver and commented configuration
placeholders in `application.properties`, but PostgreSQL/Aurora is not currently
an out-of-the-box deployment target. Switching requires datasource configuration
and a review of the Flyway schema, particularly SQLite's integer representation
of booleans, followed by integration testing against PostgreSQL.

---

## Project Structure

```
poker-server/
├── src/main/java/com/poker/
│   ├── engine/
│   │   ├── card/        → Card, Deck, Rank, Suit
│   │   ├── eval/        → HandRank, HandResult, HandEvaluator,
│   │   │                  OmahaHandEvaluator, LowHandResult
│   │   └── game/        → GameVariant, TexasHoldemVariant, OmahaVariant,
│   │                       VariantRegistry, BettingStructure, Player, Pot,
│   │                       HiLoPotResolver, BettingRound, PlayerAction,
│   │                       GameSession, GameConfig, GameStateView, RaiseBounds
│   └── server/
│       ├── ws/          → PokerWebSocket, InboundMessage, OutboundMessage
│       ├── rest/        → LobbyResource, AuthResource, AdminResource,
│       │                  ScoreboardResource
│       ├── room/        → GameRoom, RoomManager, DealerRotation
│       ├── auth/        → DataSeeder, PokerAuthMechanism, SessionStore
│       ├── service/     → Room and game persistence
│       ├── model/       → PlayerAccount, InviteCode, GameRecord,
│       │                  PlayerGameResult, HandHistory
│       └── repo/        → PlayerAccountRepository, InviteCodeRepository,
│                          GameRecordRepository, PlayerGameResultRepository,
│                          HandHistoryRepository
├── src/main/resources/
│   ├── application.properties
│   └── db/migration/
├── src/test/java/       # JUnit 5 backend tests (mirrors main package structure)
├── frontend/
│   └── src/
│       ├── components/
│       ├── hooks/
│       ├── types/
│       ├── App.tsx
│       └── main.tsx
├── pom.xml
└── CLAUDE.md
```

---

## REST API

| Method | Path | Description | Role |
|--------|------|-------------|------|
| POST | `/api/auth/login` | Login | — |
| POST | `/api/auth/register` | Register with invite code | — |
| POST | `/api/auth/guest` | Start a guest session | — |
| POST | `/api/auth/logout` | End session | — |
| GET | `/api/auth/me` | Current user info | — |
| POST | `/api/auth/change-password` | Change own password | Authenticated |
| POST | `/api/lobby/create` | Create room (with variant) | PLAYER/ADMIN |
| GET | `/api/lobby/rooms` | List active rooms | Authenticated |
| GET | `/api/lobby/rooms/{roomId}` | Get room details | Authenticated |
| DELETE | `/api/lobby/rooms/{roomId}` | Delete an empty room | ADMIN |
| POST | `/api/admin/invite-codes/generate` | Generate invite codes | ADMIN |
| GET | `/api/admin/invite-codes` | List invite codes | ADMIN |
| DELETE | `/api/admin/invite-codes/{codeId}` | Delete an unused invite code | ADMIN |
| GET | `/api/admin/players` | List players | ADMIN |
| POST | `/api/admin/players/{id}/reset-password` | Reset a player's password | ADMIN |
| GET | `/api/scoreboard` | Leaderboard | Authenticated |
| GET | `/api/scoreboard/games` | Game history | Authenticated |
| GET | `/api/scoreboard/games/{gameId}/hands` | Hand history | Authenticated |

---

## WebSocket Protocol

JSON over WebSocket at `/ws/game/{roomId}`. Identity from session cookie.

**Client → server**
```json
{ "type": "START_HAND" }
{ "type": "ACTION", "action": "FOLD" }
{ "type": "ACTION", "action": "CHECK" }
{ "type": "ACTION", "action": "CALL" }
{ "type": "ACTION", "action": "RAISE", "amount": 40 }
{ "type": "ACTION", "action": "ALL_IN" }
{ "type": "REBUY" }
{ "type": "ASSIGN_HOST", "targetPlayerId": "uuid…" }
{ "type": "CHAT", "text": "Nice hand!" }
{ "type": "SELECT_VARIANT", "variantKey": "OMAHA" }
```

**Server → client**
```json
{ "type": "GAME_STATE", "state": { "…": "personalized per player" } }
{ "type": "HAND_RESULT", "highWinners": ["Alice"], "lowWinners": [] }
{ "type": "PLAYER_JOINED", "playerName": "Bob" }
{ "type": "PLAYER_LEFT",   "playerName": "Bob" }
{ "type": "ERROR", "message": "Not your turn" }
```

Notes:
- `GAME_STATE` includes `raiseBounds` (min/max) when RAISE is a valid action.
- `HAND_RESULT` includes both `highWinners` and `lowWinners` (Hi-Lo games; `lowWinners` is empty for high-only).
- Dealer's Choice asks the current dealer to select a variant before the next hand; Texas Hold'em is used when the selection timer expires.
