import { useState } from 'react';
import Lobby from './components/Lobby';
import PokerTable from './components/PokerTable';
import Scoreboard from './components/Scoreboard';
import { useWebSocket } from './hooks/useWebSocket';
import './App.css';

type Screen =
  | { name: 'lobby' }
  | { name: 'game'; roomId: string; playerName: string; isHost: boolean; roomName: string };

const SESSION_KEY = 'poker_session';

function loadSession(): Screen {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY);
    if (raw) return JSON.parse(raw) as Screen;
  } catch {
    // ignore malformed storage
  }
  return { name: 'lobby' };
}

export default function App() {
  const [screen, setScreen] = useState<Screen>(loadSession);

  function handleJoin(roomId: string, playerName: string, isHost: boolean, roomName: string) {
    const next: Screen = { name: 'game', roomId, playerName, isHost, roomName };
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(next));
    setScreen(next);
  }

  function handleLeave() {
    sessionStorage.removeItem(SESSION_KEY);
    setScreen({ name: 'lobby' });
  }

  if (screen.name === 'lobby') {
    return <Lobby onJoin={handleJoin} />;
  }

  return (
    <GameScreen
      roomId={screen.roomId}
      playerName={screen.playerName}
      isHost={screen.isHost}
      initialRoomName={screen.roomName}
      onLeave={handleLeave}
    />
  );
}

// ── Game screen ───────────────────────────────────────────────────────────────

interface GameScreenProps {
  roomId: string;
  playerName: string;
  isHost: boolean;
  initialRoomName: string;
  onLeave: () => void;
}

function GameScreen({ roomId, playerName, isHost, initialRoomName, onLeave }: GameScreenProps) {
  const {
    gameState,
    connectedPlayers,
    scoreboard,
    roomName,
    connected,
    error,
    lastHandResult,
    sendAction,
    startHand,
    sendRebuy,
  } = useWebSocket(roomId, playerName);

  // roomName from server supersedes what was set at create/join time
  const displayName = roomName !== roomId ? roomName : initialRoomName;

  const handInProgress = gameState !== null &&
    gameState.stage !== 'SHOWDOWN' &&
    gameState.handNumber > 0;

  return (
    <div className="game-screen">
      {/* ── Header ──────────────────────────────────────────────────────── */}
      <header className="game-header">
        <div className="game-header__room">
          <span className="game-header__room-name">{displayName}</span>
          {displayName !== roomId && (
            <span className="game-header__room-id">{roomId}</span>
          )}
        </div>
        <div className="game-header__status">
          <span className={`conn-dot ${connected ? 'conn-dot--on' : 'conn-dot--off'}`} />
          {connected ? 'Connected' : 'Reconnecting…'}
        </div>
        <button className="game-header__leave" onClick={onLeave}>
          Leave
        </button>
      </header>

      {/* ── Error toast ─────────────────────────────────────────────────── */}
      {error && <div className="error-toast">{error}</div>}

      {/* ── Disconnected overlay ─────────────────────────────────────────── */}
      {!connected && (
        <div className="disconnect-overlay">
          <div className="disconnect-overlay__box">
            <span>Disconnected</span>
            <span className="disconnect-overlay__sub">Reconnecting…</span>
          </div>
        </div>
      )}

      {/* ── Main area + right sidebar ────────────────────────────────────── */}
      <div className="game-area">
        <div className="game-area__main">
          {!handInProgress && gameState === null && (
            <WaitingRoom
              roomId={roomId}
              roomName={displayName}
              playerName={playerName}
              isHost={isHost}
              players={connectedPlayers}
              onStartHand={startHand}
            />
          )}
          {gameState !== null && (
            <PokerTable
              gameState={gameState}
              myId={playerName}
              isHost={isHost}
              connectedPlayers={connectedPlayers}
              lastHandResult={lastHandResult}
              onAction={sendAction}
              onStartHand={startHand}
            />
          )}
        </div>

        <div className="game-area__sidebar">
          <Scoreboard
            entries={scoreboard}
            myId={playerName}
            onRebuy={sendRebuy}
          />
        </div>
      </div>
    </div>
  );
}

// ── Pre-game waiting room ─────────────────────────────────────────────────────

interface WaitingRoomProps {
  roomId: string;
  roomName: string;
  playerName: string;
  isHost: boolean;
  players: string[];
  onStartHand: () => void;
}

function WaitingRoom({ roomId, roomName, playerName, isHost, players, onStartHand }: WaitingRoomProps) {
  const hasCustomName = roomName !== roomId;
  return (
    <div className="waiting-room">
      <div className="waiting-room__card">
        {hasCustomName && (
          <h2 className="waiting-room__title">{roomName}</h2>
        )}
        {!hasCustomName && (
          <h2 className="waiting-room__title">Waiting for players</h2>
        )}

        <div className="waiting-room__room-code">
          <span className="waiting-room__room-label">Room code</span>
          <span className="waiting-room__room-id">{roomId}</span>
          <span className="waiting-room__room-hint">Share this with friends</span>
        </div>

        <div className="waiting-room__players">
          <div className="waiting-room__players-title">
            Players ({players.length})
          </div>
          {players.map(name => (
            <div key={name} className="waiting-room__player">
              <span className="waiting-room__player-dot" />
              {name}
              {name === playerName && <span className="waiting-room__you"> (you)</span>}
              {isHost && name === playerName && (
                <span className="waiting-room__host-badge">host</span>
              )}
            </div>
          ))}
          {players.length === 0 && (
            <div className="waiting-room__empty">Connecting…</div>
          )}
        </div>

        {isHost ? (
          <div className="waiting-room__start">
            <button
              className="waiting-room__start-btn"
              onClick={onStartHand}
              disabled={players.length < 2}
              title={players.length < 2 ? 'Need at least 2 players' : undefined}
            >
              Start game
            </button>
            {players.length < 2 && (
              <p className="waiting-room__start-hint">
                Waiting for at least one more player…
              </p>
            )}
          </div>
        ) : (
          <p className="waiting-room__waiting-msg">
            Waiting for the host to start the game…
          </p>
        )}
      </div>
    </div>
  );
}
