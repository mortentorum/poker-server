# Poker Server

Online multiplayer poker platform — cash game style with configurable blinds and starting chips.

**Current phase**: Phase 3 — Omaha variants (Hi-Lo, Omaha 5/6).

Supported variants: Texas Hold'em (no-limit), Omaha / Omaha 5 / Omaha 6 (pot-limit), Omaha Hi-Lo / Omaha 5 Hi-Lo / Omaha 6 Hi-Lo (pot-limit, hi-lo split).

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Backend | Java 25 LTS, Quarkus (WebSockets Next, REST Jackson, Hibernate ORM Panache, Security JPA, Flyway), Maven |
| Frontend | React 18+, TypeScript, Vite |
| Testing | JUnit 5 + AssertJ |
| Database | SQLite (dev/test), Aurora PostgreSQL (prod) |

---

## Running Locally

Two terminals required.

**Prerequisites**: Java 25 JDK, Node.js 18+ with npm.

### Terminal 1 — backend

```bash
./mvnw quarkus:dev
```

Quarkus starts on **http://localhost:8080** with live reload.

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
mvn package -Dquarkus.package.jar.type=uber-jar   # full jar for deployment

# Frontend
cd frontend && npm run build

# Database reset (dev)
# Delete poker-dev.db and restart Quarkus
```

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
│       ├── room/        → GameRoom, RoomManager
│       ├── auth/        → CustomIdentityProvider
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
| POST | `/api/auth/logout` | End session | — |
| GET | `/api/auth/me` | Current user info | — |
| POST | `/api/lobby/create` | Create room (with variant) | PLAYER |
| GET | `/api/lobby/rooms` | List active rooms | PLAYER |
| POST | `/api/admin/invite-codes/generate` | Generate invite codes | ADMIN |
| GET | `/api/admin/invite-codes` | List invite codes | ADMIN |
| GET | `/api/admin/players` | List players | ADMIN |
| GET | `/api/scoreboard` | Leaderboard | PLAYER |
| GET | `/api/scoreboard/games` | Game history | PLAYER |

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
