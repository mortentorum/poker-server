-- ── Persistent room definitions ───────────────────────────────────────────────
-- Rooms survive backend restarts; they are only removed when an admin explicitly
-- deletes them via the REST API.

CREATE TABLE room_state (
    room_id                TEXT PRIMARY KEY,
    room_name              TEXT NOT NULL,
    host_player_id         TEXT NOT NULL,
    starting_chips         INTEGER NOT NULL,
    small_blind            INTEGER NOT NULL,
    big_blind              INTEGER NOT NULL,
    action_timeout_seconds INTEGER NOT NULL DEFAULT 0,
    last_dealer_player_id  TEXT,
    created_at             TEXT NOT NULL,
    updated_at             TEXT NOT NULL
);

-- ── Per-player chip state within a room ───────────────────────────────────────
-- One row per player who is currently participating (deleted when the room resets).
-- Allows the server to restore chip counts after a restart without completing the
-- active game session.

CREATE TABLE room_player_state (
    id            TEXT PRIMARY KEY,
    room_id       TEXT NOT NULL REFERENCES room_state(room_id) ON DELETE CASCADE,
    player_id     TEXT NOT NULL,
    player_name   TEXT NOT NULL,
    chips         INTEGER NOT NULL,
    total_buyins  INTEGER NOT NULL,
    seat_order    INTEGER NOT NULL,
    UNIQUE(room_id, player_id)
);
