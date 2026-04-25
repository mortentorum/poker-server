import { useState, useEffect, useRef } from 'react';
import { AuthProvider, useAuth } from './contexts/AuthContext';
import LoginPage from './components/LoginPage';
import RegisterPage from './components/RegisterPage';
import Lobby from './components/Lobby';
import NavBar from './components/NavBar';
import PokerTable from './components/PokerTable';
import Scoreboard from './components/Scoreboard';
import Chat from './components/Chat';
import ActionLog from './components/ActionLog';
import AdminPanel from './components/AdminPanel';
import { useWebSocket } from './hooks/useWebSocket';
import { useSettings } from './hooks/useSettings';
import type { DealerChoiceRequest } from './types/game';
import './App.css';

// ── Root: wrap everything in AuthProvider ─────────────────────────────────────

export default function App() {
  return (
    <AuthProvider>
      <AppInner />
    </AuthProvider>
  );
}

// ── Auth gate ─────────────────────────────────────────────────────────────────

type AuthScreen = 'login' | 'register';
type AppPage    = 'lobby' | 'scoreboard' | 'admin';

type Screen =
  | { name: 'lobby' }
  | { name: 'game'; roomId: string; roomName: string };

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

function AppInner() {
  const { player, loading } = useAuth();
  const [authScreen, setAuthScreen] = useState<AuthScreen>('login');

  if (loading) {
    return (
      <div className="app-loading">
        <span>Loading…</span>
      </div>
    );
  }

  if (!player) {
    return authScreen === 'login'
      ? <LoginPage    onRegister={() => setAuthScreen('register')} />
      : <RegisterPage onLogin={() => setAuthScreen('login')} />;
  }

  return <AuthenticatedApp />;
}

// ── Main authenticated app ────────────────────────────────────────────────────

function AuthenticatedApp() {
  const [screen,  setScreen]  = useState<Screen>(loadSession);
  const [navPage, setNavPage] = useState<AppPage>('lobby');

  function handleJoin(roomId: string, _isHost: boolean, roomName: string) {
    const next: Screen = { name: 'game', roomId, roomName };
    sessionStorage.setItem(SESSION_KEY, JSON.stringify(next));
    setScreen(next);
  }

  function handleLeave() {
    sessionStorage.removeItem(SESSION_KEY);
    setScreen({ name: 'lobby' });
    setNavPage('lobby');
  }

  // While in a game, don't show the nav bar + page routing
  if (screen.name === 'game') {
    return (
      <GameScreen
        roomId={screen.roomId}
        initialRoomName={screen.roomName}
        onLeave={handleLeave}
      />
    );
  }

  return (
    <div className="app-layout">
      <NavBar activePage={navPage} onNavigate={p => { setNavPage(p); setScreen({ name: 'lobby' }); }} />
      <main className="app-main">
        {navPage === 'lobby'      && <Lobby onJoin={handleJoin} />}
        {navPage === 'scoreboard' && <GlobalScoreboard />}
        {navPage === 'admin'      && <AdminPanel />}
      </main>
    </div>
  );
}

// ── Global scoreboard page ────────────────────────────────────────────────────

interface ScoreboardRow {
  playerId: string;
  displayName: string;
  totalChipDelta: number;
  gamesPlayed: number;
  gamesWon: number;
  totalHandsPlayed: number;
  totalHandsWon: number;
}

function GlobalScoreboard() {
  const [rows, setRows] = useState<ScoreboardRow[]>([]);
  const [loaded, setLoaded] = useState(false);

  useEffect(() => {
    fetch('/api/scoreboard', { credentials: 'include' })
      .then(r => r.ok ? r.json() : [])
      .then((data: ScoreboardRow[]) => { setRows(data); setLoaded(true); })
      .catch(() => setLoaded(true));
  }, []);

  if (!loaded) return <div className="scoreboard-loading">Loading scoreboard…</div>;

  if (rows.length === 0) {
    return (
      <div className="scoreboard-empty">
        <p>No completed games yet. Play some hands and come back!</p>
      </div>
    );
  }

  return (
    <div className="global-scoreboard">
      <h2 className="global-scoreboard__title">Leaderboard</h2>
      <table className="global-scoreboard__table">
        <thead>
          <tr>
            <th>#</th>
            <th>Player</th>
            <th>Net chips</th>
            <th>Games</th>
            <th>Wins</th>
            <th>Hands</th>
            <th>Win rate</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((row, i) => (
            <tr key={row.playerId} className={i === 0 ? 'global-scoreboard__first' : ''}>
              <td className="global-scoreboard__rank">{i + 1}</td>
              <td>{row.displayName}</td>
              <td className={row.totalChipDelta >= 0 ? 'chip-positive' : 'chip-negative'}>
                {row.totalChipDelta >= 0 ? '+' : ''}{row.totalChipDelta}
              </td>
              <td>{row.gamesPlayed}</td>
              <td>{row.gamesWon}</td>
              <td>{row.totalHandsPlayed}</td>
              <td>
                {row.totalHandsPlayed > 0
                  ? `${Math.round((row.totalHandsWon / row.totalHandsPlayed) * 100)}%`
                  : '—'}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

// ── In-game screen ────────────────────────────────────────────────────────────

interface GameScreenProps {
  roomId: string;
  initialRoomName: string;
  onLeave: () => void;
}

/** Detect whether we should use the mobile layout based on settings + window width. */
function useIsMobile(mobileLayout: 'auto' | 'desktop' | 'mobile'): boolean {
  const [windowWidth, setWindowWidth] = useState(() => window.innerWidth);
  useEffect(() => {
    const handler = () => setWindowWidth(window.innerWidth);
    window.addEventListener('resize', handler);
    return () => window.removeEventListener('resize', handler);
  }, []);
  if (mobileLayout === 'mobile')  return true;
  if (mobileLayout === 'desktop') return false;
  return windowWidth <= 768;
}

function GameScreen({ roomId, initialRoomName, onLeave }: GameScreenProps) {
  const { player } = useAuth();
  const myId       = player?.id ?? '';
  const myName     = player?.displayName ?? '';

  const { settings, update: updateSettings } = useSettings();
  const isMobile = useIsMobile(settings.mobileLayout);

  const [showSettings,   setShowSettings]   = useState(false);
  const [showScoreboard, setShowScoreboard] = useState(() => window.innerWidth > 768);
  const [showChat,       setShowChat]       = useState(false);
  const [showLog,        setShowLog]        = useState(false);

  // On mobile only one sidebar section is visible at a time. Header buttons + the
  // in-overlay tab strip both go through this so the panels stay mutually exclusive.
  function openPanel(panel: 'scoreboard' | 'log' | 'chat') {
    if (isMobile) {
      setShowScoreboard(panel === 'scoreboard');
      setShowLog(panel === 'log');
      setShowChat(panel === 'chat');
    } else {
      if (panel === 'scoreboard') setShowScoreboard(s => !s);
      if (panel === 'log')        setShowLog(s => !s);
      if (panel === 'chat')       setShowChat(s => !s);
    }
  }

  const {
    gameState,
    connectedPlayers,
    scoreboard,
    roomName,
    hostPlayerId,
    nextDealerPlayerId,
    dealerChoiceRequest,
    connected,
    error,
    lastHandResult,
    chatMessages,
    actionLog,
    sendAction,
    startHand,
    sendRebuy,
    assignHost,
    sendChat,
    selectVariant,
  } = useWebSocket(roomId);

  // Unread chat count — number of messages received since chat was last open.
  // Tracked by remembering chatMessages.length at the moment chat was open;
  // unread is just (current - lastSeen) when chat is closed.
  const lastSeenChatLen = useRef(chatMessages.length);
  useEffect(() => {
    if (showChat) lastSeenChatLen.current = chatMessages.length;
  }, [showChat, chatMessages.length]);

  const unreadChat = showChat ? 0 : Math.max(0, chatMessages.length - lastSeenChatLen.current);

  const displayName    = roomName !== roomId ? roomName : initialRoomName;
  const handInProgress = gameState !== null &&
    gameState.stage !== 'SHOWDOWN' &&
    gameState.handNumber > 0;

  const isHost    = hostPlayerId === myId;
  const hostName  = scoreboard.find(e => e.playerId === hostPlayerId)?.name ?? null;

  return (
    <div className={`game-screen ${isMobile ? 'game-screen--mobile' : ''}`}>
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
          {!isMobile && (connected ? 'Connected' : 'Reconnecting…')}
        </div>
        <div className="game-header__actions">
          {/* Scoreboard toggle */}
          <button
            className={`game-header__panel-btn ${showScoreboard ? 'game-header__panel-btn--active' : ''}`}
            onClick={() => openPanel('scoreboard')}
            title="Scoreboard"
            aria-label="Toggle scoreboard"
          >
            ⬜
          </button>
          {/* Action log toggle */}
          <button
            className={`game-header__panel-btn ${showLog ? 'game-header__panel-btn--active' : ''}`}
            onClick={() => openPanel('log')}
            title="Action log"
            aria-label="Toggle action log"
          >
            📜
          </button>
          {/* Chat toggle with unread badge */}
          <button
            className={`game-header__panel-btn ${showChat ? 'game-header__panel-btn--active' : ''} ${unreadChat > 0 && !showChat ? 'game-header__panel-btn--unread' : ''}`}
            onClick={() => openPanel('chat')}
            title={unreadChat > 0 ? `Chat — ${unreadChat} new` : 'Chat'}
            aria-label="Toggle chat"
          >
            💬
            {unreadChat > 0 && (
              <span className="game-header__badge">{unreadChat > 9 ? '9+' : unreadChat}</span>
            )}
          </button>
          <button
            className={`game-header__settings-btn ${showSettings ? 'game-header__settings-btn--active' : ''}`}
            onClick={() => setShowSettings(s => !s)}
            title="Settings"
          >
            ⚙
          </button>
          <button className="game-header__leave" onClick={onLeave}>
            Leave
          </button>
        </div>
      </header>

      {/* ── Settings panel ──────────────────────────────────────────────── */}
      {showSettings && (
        <div className="settings-panel">
          <label className="settings-panel__item">
            <input
              type="checkbox"
              checked={settings.fourColorDeck}
              onChange={e => updateSettings({ fourColorDeck: e.target.checked })}
            />
            Four-color deck
            <span className="settings-panel__hint">♥ red  ♦ blue  ♣ green  ♠ black</span>
          </label>
          <label className="settings-panel__item">
            <input
              type="checkbox"
              checked={settings.showCurrentHand}
              onChange={e => updateSettings({ showCurrentHand: e.target.checked })}
            />
            Show my current best hand
          </label>
          <label className="settings-panel__item settings-panel__item--scale">
            Card size
            <input
              type="range"
              min="0.6"
              max="1.6"
              step="0.1"
              value={settings.cardScale ?? 1.0}
              onChange={e => updateSettings({ cardScale: parseFloat(e.target.value) })}
              className="settings-panel__scale-slider"
            />
            <span className="settings-panel__scale-value">
              {Math.round((settings.cardScale ?? 1.0) * 100)}%
            </span>
          </label>
          <label className="settings-panel__item">
            Display mode
            <select
              className="settings-panel__select"
              value={settings.mobileLayout}
              onChange={e => updateSettings({ mobileLayout: e.target.value as 'auto' | 'desktop' | 'mobile' })}
            >
              <option value="auto">Auto-detect</option>
              <option value="desktop">Desktop</option>
              <option value="mobile">Mobile</option>
            </select>
          </label>
        </div>
      )}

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

      {/* ── Main area ────────────────────────────────────────────────────── */}
      <div className="game-area">
        <div className="game-area__main">
          {/* Before first hand: waiting room (no DC request) or DC picker (DC request pending) */}
          {!handInProgress && gameState === null && !dealerChoiceRequest && (
            <WaitingRoom
              roomId={roomId}
              roomName={displayName}
              myName={myName}
              isHost={isHost}
              hostName={hostName}
              players={connectedPlayers}
              onStartHand={startHand}
            />
          )}
          {/* Dealer's-choice picker shown before first hand (no gameState yet) */}
          {!handInProgress && gameState === null && dealerChoiceRequest && (
            <PreGameDealerPicker
              request={dealerChoiceRequest}
              myId={myId}
              onSelect={selectVariant}
            />
          )}
          {gameState !== null && (
            <PokerTable
              gameState={gameState}
              myId={myId}
              isHost={isHost}
              nextDealerPlayerId={nextDealerPlayerId}
              dealerChoiceRequest={dealerChoiceRequest}
              connectedPlayers={connectedPlayers}
              lastHandResult={lastHandResult}
              actionLog={actionLog}
              settings={settings}
              onAction={sendAction}
              onStartHand={startHand}
              onSelectVariant={selectVariant}
            />
          )}
        </div>

        {/* ── Sidebar (desktop: permanent panels; mobile: overlay) ─────── */}
        {(showScoreboard || showChat || showLog) && (
          <div className={`game-area__sidebar ${isMobile ? 'game-area__sidebar--overlay' : ''}`}>
            {isMobile && (
              <>
                <button
                  className="sidebar-close-btn"
                  onClick={() => { setShowScoreboard(false); setShowChat(false); setShowLog(false); }}
                  aria-label="Close panel"
                >
                  ✕
                </button>
                <div className="sidebar-tabs" role="tablist">
                  <button
                    role="tab"
                    aria-selected={showScoreboard}
                    className={`sidebar-tab ${showScoreboard ? 'sidebar-tab--active' : ''}`}
                    onClick={() => openPanel('scoreboard')}
                  >
                    Scoreboard
                  </button>
                  <button
                    role="tab"
                    aria-selected={showLog}
                    className={`sidebar-tab ${showLog ? 'sidebar-tab--active' : ''}`}
                    onClick={() => openPanel('log')}
                  >
                    Log
                  </button>
                  <button
                    role="tab"
                    aria-selected={showChat}
                    className={`sidebar-tab ${showChat ? 'sidebar-tab--active' : ''} ${unreadChat > 0 && !showChat ? 'sidebar-tab--unread' : ''}`}
                    onClick={() => openPanel('chat')}
                  >
                    Chat
                    {unreadChat > 0 && (
                      <span className="sidebar-tab__badge">{unreadChat > 9 ? '9+' : unreadChat}</span>
                    )}
                  </button>
                </div>
              </>
            )}

            {/* Scoreboard section */}
            {showScoreboard && (
              <div className="sidebar-section">
                {!isMobile && (
                  <div
                    className="sidebar-section__header"
                    onClick={() => setShowScoreboard(false)}
                    title="Hide scoreboard"
                  >
                    <span>Scoreboard</span>
                    <span className="sidebar-section__toggle">▲</span>
                  </div>
                )}
                <Scoreboard
                  entries={scoreboard}
                  myId={myId}
                  hostPlayerId={hostPlayerId}
                  isHost={isHost}
                  onRebuy={sendRebuy}
                  onAssignHost={assignHost}
                />
              </div>
            )}

            {/* Action log section */}
            {showLog && (
              <div className="sidebar-section sidebar-section--log">
                {!isMobile && (
                  <div
                    className="sidebar-section__header"
                    onClick={() => setShowLog(false)}
                    title="Hide action log"
                  >
                    <span>Action log</span>
                    <span className="sidebar-section__toggle">▲</span>
                  </div>
                )}
                <ActionLog items={actionLog} myId={myId} />
              </div>
            )}

            {/* Chat section */}
            {showChat && (
              <div className="sidebar-section sidebar-section--chat">
                {!isMobile && (
                  <div
                    className="sidebar-section__header"
                    onClick={() => setShowChat(false)}
                    title="Hide chat"
                  >
                    <span>Chat</span>
                    <span className="sidebar-section__toggle">▲</span>
                  </div>
                )}
                <Chat
                  messages={chatMessages}
                  myName={myName}
                  onSend={sendChat}
                />
              </div>
            )}
          </div>
        )}

        {/* Desktop: collapsed section stubs when panels are hidden */}
        {!isMobile && (!showScoreboard || !showLog || !showChat) && (
          <div className="game-area__sidebar-stubs">
            {!showScoreboard && (
              <button
                className="sidebar-stub"
                onClick={() => setShowScoreboard(true)}
                title="Show scoreboard"
              >
                Scoreboard ▼
              </button>
            )}
            {!showLog && (
              <button
                className="sidebar-stub"
                onClick={() => setShowLog(true)}
                title="Show action log"
              >
                Action log ▼
              </button>
            )}
            {!showChat && (
              <button
                className={`sidebar-stub ${unreadChat > 0 ? 'sidebar-stub--unread' : ''}`}
                onClick={() => setShowChat(true)}
                title={unreadChat > 0 ? `Show chat — ${unreadChat} new` : 'Show chat'}
              >
                Chat ▼
                {unreadChat > 0 && (
                  <span className="sidebar-stub__badge">{unreadChat > 9 ? '9+' : unreadChat}</span>
                )}
              </button>
            )}
          </div>
        )}
      </div>
    </div>
  );
}

// ── Pre-game waiting room ─────────────────────────────────────────────────────

interface WaitingRoomProps {
  roomId: string;
  roomName: string;
  myName: string;
  isHost: boolean;
  hostName: string | null;
  players: string[];
  onStartHand: () => void;
}

// ── Pre-game dealer's-choice picker ──────────────────────────────────────────

interface PreGameDealerPickerProps {
  request: DealerChoiceRequest;
  myId: string;
  onSelect: (variantKey: string) => void;
}

function PreGameDealerPicker({ request, myId, onSelect }: PreGameDealerPickerProps) {
  const [picked, setPicked] = useState(request.variants[0]?.key ?? 'TEXAS_HOLDEM');
  const [remaining, setRemaining] = useState(0);
  const amDealer = request.dealerPlayerId === myId;

  useEffect(() => {
    const tick = () => {
      const secs = Math.max(0, Math.ceil((request.deadlineMs - Date.now()) / 1000));
      setRemaining(secs);
    };
    tick();
    const id = setInterval(tick, 500);
    return () => clearInterval(id);
  }, [request.deadlineMs]);

  return (
    <div className="waiting-room">
      <div className="waiting-room__card">
        <h2 className="waiting-room__title">Dealer's Choice</h2>
        {amDealer ? (
          <>
            <p className="waiting-room__waiting-msg">
              You're the dealer — pick a game ({remaining}s)
            </p>
            <div className="waiting-room__start">
              <select
                className="lobby__input lobby__input--sm"
                value={picked}
                onChange={e => setPicked(e.target.value)}
                style={{ marginBottom: '12px' }}
              >
                {request.variants.map(v => (
                  <option key={v.key} value={v.key}>{v.name}</option>
                ))}
              </select>
              <button
                className="waiting-room__start-btn"
                onClick={() => onSelect(picked)}
              >
                Start hand
              </button>
            </div>
          </>
        ) : (
          <p className="waiting-room__waiting-msg">
            Waiting for {request.dealerName} to pick a game… ({remaining}s)
          </p>
        )}
      </div>
    </div>
  );
}

// ── Pre-game waiting room ─────────────────────────────────────────────────────

function WaitingRoom({ roomId, roomName, myName, isHost, hostName, players, onStartHand }: WaitingRoomProps) {
  const hasCustomName = roomName !== roomId;
  return (
    <div className="waiting-room">
      <div className="waiting-room__card">
        {hasCustomName
          ? <h2 className="waiting-room__title">{roomName}</h2>
          : <h2 className="waiting-room__title">Waiting for players</h2>
        }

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
              {name === myName && <span className="waiting-room__you"> (you)</span>}
              {name === hostName && (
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
