import { useEffect, useState } from 'react';
import { useAuth } from '../contexts/AuthContext';
import type { GameConfig, RoomSummary } from '../types/game';
import { VARIANTS } from '../types/game';
import './Lobby.css';

interface Props {
  onJoin: (roomId: string, isHost: boolean, roomName: string) => void;
}

const DEFAULT_CONFIG: GameConfig = {
  startingChips: 200,
  smallBlind: 1,
  bigBlind: 2,
  actionTimeoutSeconds: 30,
};

export default function Lobby({ onJoin }: Props) {
  const { player } = useAuth();
  const [roomName,      setRoomName]      = useState('');
  const [joinRoomId,    setJoinRoomId]    = useState('');
  const [rooms,         setRooms]         = useState<RoomSummary[]>([]);
  const [error,         setError]         = useState<string | null>(null);
  const [config,        setConfig]        = useState<GameConfig>(DEFAULT_CONFIG);
  const [variantKey,    setVariantKey]    = useState('TEXAS_HOLDEM');
  const [dcTimeout,     setDcTimeout]     = useState(30);
  const [showAdvanced,  setShowAdvanced]  = useState(false);

  const isDealersChoice = variantKey === 'DEALERS_CHOICE';

  useEffect(() => {
    let cancelled = false;

    async function poll() {
      await fetchRooms();
      if (!cancelled) setTimeout(poll, 3000);
    }

    void poll();
    return () => { cancelled = true; };
  }, []);

  async function fetchRooms() {
    try {
      const res = await fetch('/api/lobby/rooms', { credentials: 'include' });
      if (res.ok) setRooms(await res.json() as RoomSummary[]);
    } catch {
      // silently ignore — server might not be up yet
    }
  }

  async function handleCreate() {
    setError(null);
    try {
      const body: Record<string, unknown> = {
        config,
        roomName: roomName.trim() || null,
        variantKey,
      };
      if (isDealersChoice) body.dealerChoiceTimeoutSeconds = dcTimeout;

      const res = await fetch('/api/lobby/create', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      });
      if (!res.ok) {
        const body = await res.json() as { error?: string };
        setError(body.error ?? 'Failed to create room');
        return;
      }
      const { roomId, roomName: createdName } = await res.json() as { roomId: string; roomName: string };
      onJoin(roomId, true, createdName);
    } catch (e) {
      setError(String(e));
    }
  }

  function handleJoin(roomId: string, rName: string) {
    setError(null);
    onJoin(roomId, false, rName);
  }

  async function handleDeleteRoom(roomId: string) {
    setError(null);
    try {
      const res = await fetch(`/api/lobby/rooms/${roomId}`, {
        method: 'DELETE',
        credentials: 'include',
      });
      if (!res.ok) {
        const body = await res.json() as { error?: string };
        setError(body.error ?? 'Failed to delete room');
        return;
      }
      await fetchRooms();
    } catch (e) {
      setError(String(e));
    }
  }

  return (
    <div className="lobby">
      <h1 className="lobby__title">
        Welcome, <span className="lobby__player-name">{player?.displayName}</span>
      </h1>

      {player?.role === 'GUEST' && (
        <div className="lobby__guest-banner">
          Playing as guest. Register to create games and track your stats.
        </div>
      )}

      <div className="lobby__card">
        {error && <div className="lobby__error">{error}</div>}

        {/* ── Create game (hidden for guests) ─────────────────────────── */}
        {player?.role !== 'GUEST' && (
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
                Game variant
                <select
                  className="lobby__input lobby__input--sm"
                  value={variantKey}
                  onChange={e => setVariantKey(e.target.value)}
                >
                  {VARIANTS.map(v => (
                    <option key={v.key} value={v.key}>
                      {v.label}{v.key !== 'DEALERS_CHOICE' ? ` (${v.bettingStructure})` : ''}
                    </option>
                  ))}
                </select>
              </label>
              {isDealersChoice && (
                <label>
                  Dealer pick timeout (seconds)
                  <input
                    type="number"
                    className="lobby__input lobby__input--sm"
                    value={dcTimeout}
                    min={5}
                    max={120}
                    onChange={e => setDcTimeout(Number(e.target.value))}
                  />
                </label>
              )}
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
                  onChange={e => setConfig(c => ({ ...c, startingChips: Number(e.target.value) }))}
                />
              </label>
              <label>
                Small blind
                <input
                  type="number"
                  className="lobby__input lobby__input--sm"
                  value={config.smallBlind}
                  min={1}
                  onChange={e => setConfig(c => ({ ...c, smallBlind: Number(e.target.value) }))}
                />
              </label>
              <label>
                Big blind
                <input
                  type="number"
                  className="lobby__input lobby__input--sm"
                  value={config.bigBlind}
                  min={1}
                  onChange={e => setConfig(c => ({ ...c, bigBlind: Number(e.target.value) }))}
                />
              </label>
              <label>
                Action timer (seconds, 0 = off)
                <input
                  type="number"
                  className="lobby__input lobby__input--sm"
                  value={config.actionTimeoutSeconds}
                  min={0}
                  onChange={e => setConfig(c => ({ ...c, actionTimeoutSeconds: Number(e.target.value) }))}
                />
              </label>
            </div>
          )}

          <button className="lobby__btn lobby__btn--create" onClick={handleCreate}>
            Create new game
          </button>
        </div>
        )}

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

      {/* ── Room list ────────────────────────────────────────────────────── */}
      {rooms.length > 0 && (
        <div className="lobby__rooms">
          <h2 className="lobby__rooms-title">Rooms</h2>
          {rooms.map(room => (
            <div key={room.roomId} className="lobby__room">
              <div className="lobby__room-info">
                <span className="lobby__room-name">{room.roomName}</span>
                <span className="lobby__room-id">{room.roomId}</span>
                <span className="lobby__room-meta">
                  {VARIANTS.find(v => v.key === room.variant)?.label ?? room.variant.replace(/_/g, ' ')}
                  {' · '}{room.blinds} blinds · {room.startingChips} chips
                  {' · '}{room.connectedPlayerCount}/{room.maxPlayers} players
                </span>
                {room.connectedPlayers.length > 0 && (
                  <span className="lobby__room-players">
                    {room.connectedPlayers.join(', ')}
                  </span>
                )}
                <span
                  className={`lobby__room-status ${
                    room.status === 'PLAYING' ? 'lobby__room-status--playing'
                    : room.status === 'EMPTY'  ? 'lobby__room-status--empty'
                    : ''
                  }`}
                >
                  {room.status}
                </span>
              </div>
              <div className="lobby__room-actions">
                <button
                  className="lobby__btn lobby__btn--sm"
                  onClick={() => handleJoin(room.roomId, room.roomName)}
                >
                  Join
                </button>
                {player?.role === 'ADMIN' && (
                  <button
                    className="lobby__btn lobby__btn--sm lobby__btn--danger"
                    onClick={() => void handleDeleteRoom(room.roomId)}
                    disabled={room.connectedPlayerCount > 0}
                    title={room.connectedPlayerCount > 0 ? 'Room has active players' : 'Delete room'}
                  >
                    Delete
                  </button>
                )}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
