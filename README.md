# Poker Server

Online multiplayer Texas Hold'em — cash game style with configurable blinds and starting chips.

**Current phase**: Phase 1b — WebSocket + React UI (in-memory, no persistence).

---

## Tech stack

| Layer | Technology |
|-------|-----------|
| Backend | Java 25, Quarkus 3.x (WebSockets Next + REST Jackson) |
| Frontend | React 18, TypeScript, Vite |
| Testing | JUnit 5 + AssertJ |
| Persistence | SQLite → Aurora PostgreSQL in later phases |

---

## Running locally

You need two terminals.

### Prerequisites

- Java 25 JDK
- Node.js 18+ with npm

### Terminal 1 — backend

```bash
./mvnw quarkus:dev
```

Quarkus starts on **http://localhost:8080** with live reload enabled.

### Terminal 2 — frontend

```bash
cd frontend
npm install      # first time only
npm run dev
```

Vite starts on **http://localhost:5173** and proxies `/api/*` and `/ws/*` to Quarkus.

**Open http://localhost:5173 in your browser, use different browser for testing several players.**

---


## Other commands

```bash
# Backend
./mvnw clean compile                              # compile only
./mvnw test                                       # run backend tests (82 tests)
mvn package -Dquarkus.package.jar.type=uber-jar   # Build full jar for deployment


# Frontend
cd frontend && npm run build                      # production build
```


## Project structure

```
poker-server/
├── src/main/java/com/poker/
│   ├── engine/          # Pure game engine (zero framework dependencies)
│   │   ├── card/        #   Card, Deck, Rank, Suit
│   │   ├── eval/        #   HandEvaluator, HandResult, HandRank
│   │   └── game/        #   GameSession, BettingRound, Pot, Player, …
│   └── server/          # Quarkus server layer
│       ├── ws/          #   WebSocket endpoint + message protocol
│       ├── room/        #   GameRoom, RoomManager
│       └── rest/        #   LobbyResource (REST API)
├── src/test/java/       # JUnit 5 backend tests
├── frontend/            # React + Vite SPA
│   └── src/
│       ├── components/  #   Lobby, PokerTable, PlayerSeat, CardDisplay, …
│       ├── hooks/       #   useWebSocket
│       └── types/       #   game.ts (shared TypeScript types)
├── pom.xml
└── CLAUDE.md            # AI assistant project instructions
```

---

## WebSocket protocol

All messages are JSON over `ws://localhost:5173/ws/game/{roomId}/{playerName}`.

**Client → server**
```json
{ "type": "START_HAND" }
{ "type": "ACTION", "action": "FOLD" }
{ "type": "ACTION", "action": "RAISE", "amount": 40 }
{ "type": "ACTION", "action": "CALL" }
{ "type": "ACTION", "action": "CHECK" }
{ "type": "ACTION", "action": "ALL_IN" }
```

**Server → client**
```json
{ "type": "GAME_STATE",    "state": { … } }
{ "type": "HAND_RESULT",   "winners": ["Alice"], "hands": { "Alice": "FLUSH" } }
{ "type": "PLAYER_JOINED", "playerName": "Bob", "seatNumber": 1 }
{ "type": "PLAYER_LEFT",   "playerName": "Bob" }
{ "type": "ERROR",         "message": "Not your turn" }
```
