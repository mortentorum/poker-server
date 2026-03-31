import { useEffect, useState } from 'react';
import type { GameConfig, RoomSummary } from '../types/game';
import './Lobby.css';

interface Props {
  onJoin: (roomId: string, playerName: string, isHost: boolean, roomName: string) => void;
}

const DEFAULT_CONFIG: GameConfig = {
  startingChips: 200,
  smallBlind: 1,
  bigBlind: 2,
  actionTimeoutSeconds: 30,
};

export default function Lobby({ onJoin }: Props) {
  const [playerName, setPlayerName]   = useState('');
  const [roomName, setRoomName]       = useState('');
  const [joinRoomId, setJoinRoomId]   = useState('');
  const [rooms, setRooms]             = useState<RoomSummary[]>([]);
  const [error, setError]             = useState<string | null>(null);
  const [config, setConfig]           = useState<GameConfig>(DEFAULT_CONFIG);
  const [showAdvanced, setShowAdvanced] = useState(false);

  // Poll room list every 3s
  useEffect(() => {
    fetchRooms();
    const id = setInterval(fetchRooms, 3000);
    return () => clearInterval(id);
  }, []);

  async function fetchRooms() {
    try {
      const res = await fetch('/api/lobby/rooms');
      if (res.ok) setRooms(await res.json() as RoomSummary[]);
    } catch {
      // silently ignore — server might not be up yet
    }
  }

  async function handleCreate() {
    if (!playerName.trim()) { setError('Enter your name first'); return; }
    setError(null);
    try {
      const res = await fetch('/api/lobby/create', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          hostName: playerName.trim(),
          config,
          roomName: roomName.trim() || null,
        }),
      });
      if (!res.ok) {
        const body = await res.json() as { error?: string };
        setError(body.error ?? 'Failed to create room');
        return;
      }
      const { roomId, roomName: createdName } = await res.json() as { roomId: string; roomName: string };
      onJoin(roomId, playerName.trim(), true, createdName);
    } catch (e) {
      setError(String(e));
    }
  }

  function handleJoin(roomId: string, rName: string) {
    if (!playerName.trim()) { setError('Enter your name first'); return; }
    setError(null);
    onJoin(roomId, playerName.trim(), false, rName);
  }

  return (
    <div className="lobby">
      <h1 className="lobby__title">♠ Poker</h1>

      <div className="lobby__card">
        <label className="lobby__label">Your name</label>
        <input
          className="lobby__input"
          value={playerName}
          onChange={e => setPlayerName(e.target.value)}
          placeholder="Enter your name"
          maxLength={20}
          onKeyDown={e => e.key === 'Enter' && handleCreate()}
        />

        {error && <div className="lobby__error">{error}</div>}

        {/* ── Create game ──────────────────────────────────────────────── */}
        <div className="lobby__section">
          <button
            className="lobby__link"
            onClick={() => setShowAdvanced(v => !v)}
          >
            {showAdvanced ? '▾' : '▸'} Game settings
          </button>

          {showAdvanced && (
            <div className="lobby__settings">
              <label>
                Room name (optional)
                <input
                  type="text"
                  className="lobby__input lobby__input--sm"
                  value={roomName}
                  maxLength={40}
                  placeholder="Auto-generated if empty"
                  onChange={e => setRoomName(e.target.value)}
                />
              </label>
              <label>
                Starting chips
                <input
                  type="number"
                  className="lobby__input lobby__input--sm"
                  value={config.startingChips}
                  min={20}
                  onChange={e =>
                    setConfig(c => ({ ...c, startingChips: Number(e.target.value) }))
                  }
                />
              </label>
              <label>
                Small blind
                <input
                  type="number"
                  className="lobby__input lobby__input--sm"
                  value={config.smallBlind}
                  min={1}
                  onChange={e =>
                    setConfig(c => ({ ...c, smallBlind: Number(e.target.value) }))
                  }
                />
              </label>
              <label>
                Big blind
                <input
                  type="number"
                  className="lobby__input lobby__input--sm"
                  value={config.bigBlind}
                  min={1}
                  onChange={e =>
                    setConfig(c => ({ ...c, bigBlind: Number(e.target.value) }))
                  }
                />
              </label>
              <label>
                Action timer (seconds, 0 = off)
                <input
                  type="number"
                  className="lobby__input lobby__input--sm"
                  value={config.actionTimeoutSeconds}
                  min={0}
                  onChange={e =>
                    setConfig(c => ({ ...c, actionTimeoutSeconds: Number(e.target.value) }))
                  }
                />
              </label>
            </div>
          )}

          <button className="lobby__btn lobby__btn--create" onClick={handleCreate}>
            Create new game
          </button>
        </div>

        {/* ── Join by ID ───────────────────────────────────────────────── */}
        <div className="lobby__section">
          <div className="lobby__join-row">
            <input
              className="lobby__input"
              value={joinRoomId}
              onChange={e => setJoinRoomId(e.target.value.toUpperCase())}
              placeholder="Room ID (e.g. ABC123)"
              maxLength={6}
            />
            <button
              className="lobby__btn"
              onClick={() => handleJoin(joinRoomId, joinRoomId)}
              disabled={!joinRoomId.trim()}
            >
              Join
            </button>
          </div>
        </div>
      </div>

      {/* ── Active rooms ─────────────────────────────────────────────────── */}
      {rooms.length > 0 && (
        <div className="lobby__rooms">
          <h2 className="lobby__rooms-title">Active rooms</h2>
          {rooms.map(room => (
            <div key={room.roomId} className="lobby__room">
              <div className="lobby__room-info">
                <span className="lobby__room-name">{room.roomName}</span>
                <span className="lobby__room-id">{room.roomId}</span>
                <span className="lobby__room-meta">
                  {room.playerCount}/{room.maxPlayers} players · {room.blinds} blinds
                </span>
                <span
                  className={`lobby__room-status ${
                    room.status === 'PLAYING' ? 'lobby__room-status--playing' : ''
                  }`}
                >
                  {room.status}
                </span>
              </div>
              <button
                className="lobby__btn lobby__btn--sm"
                onClick={() => handleJoin(room.roomId, room.roomName)}
              >
                Join
              </button>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
