import { useEffect, useState } from 'react';
import type { PlayerView } from '../types/game';
import CardDisplay from './CardDisplay';
import './PlayerSeat.css';

interface Props {
  player: PlayerView;
  isCurrentTurn: boolean;
  isMe: boolean;
  isDealer?: boolean;
  connected?: boolean;
  handDescription?: string; // shown at showdown
  lastAction?: string; // e.g. "Check", "Bet 20", "Call 10"
  actionDeadlineMs?: number; // epoch ms when turn expires; 0 or absent = no timer
  fourColor?: boolean;
}

export default function PlayerSeat({
  player,
  isCurrentTurn,
  isMe,
  isDealer = false,
  connected,
  handDescription,
  lastAction,
  actionDeadlineMs = 0,
  fourColor = false,
}: Props) {
  // Countdown timer state for the active player's clock
  const [secondsLeft, setSecondsLeft] = useState(0);
  const [totalMs, setTotalMs] = useState(0);

  useEffect(() => {
    if (!actionDeadlineMs) { setSecondsLeft(0); setTotalMs(0); return; }
    // Capture total duration the first time we see this deadline
    setTotalMs(actionDeadlineMs - Date.now());
    const tick = () => setSecondsLeft(Math.max(0, Math.ceil((actionDeadlineMs - Date.now()) / 1000)));
    tick();
    const id = setInterval(tick, 250);
    return () => clearInterval(id);
  }, [actionDeadlineMs]);
  const classes = [
    'player-seat',
    isCurrentTurn  ? 'player-seat--active'   : '',
    player.folded  ? 'player-seat--folded'   : '',
    player.allIn   ? 'player-seat--allin'    : '',
    isMe           ? 'player-seat--me'       : '',
  ].filter(Boolean).join(' ');

  // Decide which cards to render
  const renderCards = () => {
    if (player.folded) return null;

    if (isMe && player.holeCards.length > 0) {
      // Show own cards face-up (small, in the seat; large display is below the table)
      const fan = player.holeCards.length >= 4;
      return (
        <div className={`player-seat__cards ${fan ? 'player-seat__cards--fan' : ''}`}>
          {player.holeCards.map((c, i) => (
            <CardDisplay key={i} card={c} faceDown={false} fourColor={fourColor} scale={0.65} />
          ))}
        </div>
      );
    }

    if (!isMe && player.holeCards.length > 0) {
      // Showdown: reveal opponent cards
      const fan = player.holeCards.length >= 4;
      return (
        <div className={`player-seat__cards ${fan ? 'player-seat__cards--fan' : ''}`}>
          {player.holeCards.map((c, i) => (
            <CardDisplay key={i} card={c} faceDown={false} fourColor={fourColor} scale={0.65} />
          ))}
        </div>
      );
    }

    if (!isMe && player.cardCount > 0) {
      // Opponent cards hidden — show backs, fanned when 4+
      const fan = player.cardCount >= 4;
      return (
        <div className={`player-seat__cards ${fan ? 'player-seat__cards--fan' : ''}`}>
          {Array.from({ length: player.cardCount }).map((_, i) => (
            <CardDisplay key={i} faceDown scale={0.65} />
          ))}
        </div>
      );
    }

    return null;
  };

  // Avatar initial — first letter of the display name, uppercased.
  const initial = (player.name?.trim()[0] ?? '?').toUpperCase();

  return (
    <div className={classes}>
      {isDealer && <span className="dealer-button">D</span>}

      <span className="player-seat__avatar" aria-hidden="true">{initial}</span>

      <div className="player-seat__info">
        <span className="player-seat__name-row">
          {connected !== undefined && (
            <span className={`player-seat__conn-dot ${connected ? 'player-seat__conn-dot--on' : 'player-seat__conn-dot--off'}`} />
          )}
          <span className="player-seat__name">{player.name}{isMe ? ' (you)' : ''}</span>
        </span>
        <span className="player-seat__chips">{player.chips} chips</span>
      </div>

      {/* Turn timer bar */}
      {actionDeadlineMs > 0 && secondsLeft > 0 && totalMs > 0 && (
        <div className="player-seat__timer-bar-wrap">
          <div
            className="player-seat__timer-bar"
            style={{ width: `${Math.max(0, Math.min(100, ((actionDeadlineMs - Date.now()) / totalMs) * 100))}%` }}
          />
          <span className="player-seat__timer-label">{secondsLeft}s</span>
        </div>
      )}

      {renderCards()}

      {lastAction && (
        <span className="player-seat__last-action">{lastAction}</span>
      )}
      {player.allIn && !player.folded && (
        <span className="player-seat__badge player-seat__badge--allin">ALL-IN</span>
      )}
      {player.folded && (
        <span className="player-seat__badge player-seat__badge--folded">FOLDED</span>
      )}
      {handDescription && (
        <span className="player-seat__hand">{handDescription.replace(/_/g, ' ')}</span>
      )}
    </div>
  );
}
