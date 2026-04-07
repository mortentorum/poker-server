-- ── Player accounts ───────────────────────────────────────────────────────────
CREATE TABLE player_account (
    id            TEXT PRIMARY KEY,
    username      TEXT NOT NULL UNIQUE,
    display_name  TEXT NOT NULL,
    password_hash TEXT NOT NULL,
    role          TEXT NOT NULL DEFAULT 'PLAYER',
    created_at    TEXT NOT NULL,
    last_login_at TEXT
);

-- ── Invite codes (admin generates; friends register with them) ────────────────
CREATE TABLE invite_code (
    id                   TEXT PRIMARY KEY,
    code                 TEXT NOT NULL UNIQUE,
    used                 INTEGER NOT NULL DEFAULT 0,
    used_by_player_id    TEXT REFERENCES player_account(id),
    created_by_player_id TEXT NOT NULL,
    created_at           TEXT NOT NULL,
    used_at              TEXT
);

-- ── One record per game room session ─────────────────────────────────────────
CREATE TABLE game_record (
    id             TEXT PRIMARY KEY,
    room_id        TEXT,
    variant_type   TEXT NOT NULL,
    starting_chips INTEGER NOT NULL,
    small_blind    INTEGER NOT NULL,
    big_blind      INTEGER NOT NULL,
    status         TEXT NOT NULL DEFAULT 'ACTIVE',
    created_at     TEXT NOT NULL,
    completed_at   TEXT
);

-- ── Per-player results for a completed game ───────────────────────────────────
CREATE TABLE player_game_result (
    id             TEXT PRIMARY KEY,
    game_record_id TEXT NOT NULL REFERENCES game_record(id),
    player_id      TEXT NOT NULL REFERENCES player_account(id),
    final_chips    INTEGER NOT NULL DEFAULT 0,
    chip_delta     INTEGER NOT NULL DEFAULT 0,
    hands_played   INTEGER NOT NULL DEFAULT 0,
    hands_won      INTEGER NOT NULL DEFAULT 0
);

-- ── Individual hand summaries (write-behind after each hand) ──────────────────
CREATE TABLE hand_history (
    id                   TEXT PRIMARY KEY,
    game_record_id       TEXT NOT NULL REFERENCES game_record(id),
    hand_number          INTEGER NOT NULL,
    actions_json         TEXT,
    community_cards_json TEXT,
    winner_ids           TEXT,
    pot_size             INTEGER NOT NULL DEFAULT 0,
    played_at            TEXT NOT NULL
);
