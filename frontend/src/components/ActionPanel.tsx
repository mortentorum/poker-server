import { useEffect, useState } from 'react';
import type { ActionType, GameState } from '../types/game';
import RaiseSlider from './RaiseSlider';
import './ActionPanel.css';

interface Props {
  gameState: GameState;
  myId: string;
  onAction: (action: ActionType, amount?: number) => void;
}

export default function ActionPanel({ gameState, myId, onAction }: Props) {
  const [showRaise, setShowRaise] = useState(false);
  const [mySecondsLeft, setMySecondsLeft] = useState(0);
  const [otherSecondsLeft, setOtherSecondsLeft] = useState(0);
  const [otherTotalMs, setOtherTotalMs] = useState(0);

  const isMyTurn = gameState.currentPlayerId === myId;
  const validActions = gameState.validActions;

  const me = gameState.players.find(p => p.id === myId);
  const myChips = me?.chips ?? 0;

  // streetBet = 0 means no bet yet this street → first aggressor "bets", not "raises"
  const isFirstBet = gameState.streetBet === 0;
  const raiseLabel = isFirstBet ? 'Bet' : 'Raise';

  // Amount needed to call: street bet level minus what I've already put in
  const myStreetBet = me?.currentBet ?? 0;
  const callAmount = gameState.streetBet - myStreetBet;

  // Slider bounds from the server's raise bounds.
  // maxRaiseTo > 0 means the server has supplied a pot-limit cap; otherwise use all-in.
  const minRaise = gameState.minRaiseTo > 0 ? gameState.minRaiseTo : gameState.streetBet + 1;
  const maxRaise = gameState.maxRaiseTo > 0 ? gameState.maxRaiseTo : myChips + myStreetBet;

  // Countdown for my own turn
  const deadline = isMyTurn ? gameState.actionDeadlineMs : 0;
  useEffect(() => {
    if (!deadline) { setMySecondsLeft(0); return; }
    const tick = () => setMySecondsLeft(Math.max(0, Math.ceil((deadline - Date.now()) / 1000)));
    tick();
    const id = setInterval(tick, 250);
    return () => clearInterval(id);
  }, [deadline]);

  // Countdown for another player's turn (drives the waiting-state indicator)
  const otherDeadline = !isMyTurn ? gameState.actionDeadlineMs : 0;
  useEffect(() => {
    if (!otherDeadline) { setOtherSecondsLeft(0); setOtherTotalMs(0); return; }
    setOtherTotalMs(otherDeadline - Date.now());
    const tick = () => setOtherSecondsLeft(Math.max(0, Math.ceil((otherDeadline - Date.now()) / 1000)));
    tick();
    const id = setInterval(tick, 250);
    return () => clearInterval(id);
  }, [otherDeadline]);

  // ── Keyboard shortcuts ───────────────────────────────────────────────────────
  useEffect(() => {
    if (!isMyTurn) return;

    function handleKey(e: KeyboardEvent) {
      // Ignore when focus is inside an input / textarea (e.g. raise slider input)
      if (e.target instanceof HTMLInputElement || e.target instanceof HTMLTextAreaElement) return;
      if (e.ctrlKey || e.metaKey || e.altKey) return;

      const key = e.key.toUpperCase();

      if (!showRaise) {
        if (key === 'F' && validActions.includes('FOLD')) {
          e.preventDefault();
          onAction('FOLD');
        } else if (key === 'C') {
          if (validActions.includes('CHECK')) { e.preventDefault(); onAction('CHECK'); }
          else if (validActions.includes('CALL')) { e.preventDefault(); onAction('CALL'); }
        } else if ((key === 'R' || key === 'B') && validActions.includes('RAISE')) {
          e.preventDefault();
          setShowRaise(true);
        } else if (key === 'A' && validActions.includes('ALL_IN')) {
          e.preventDefault();
          onAction('ALL_IN');
        }
      } else {
        // Raise slider is open — Escape cancels
        if (key === 'ESCAPE') {
          e.preventDefault();
          setShowRaise(false);
        }
      }
    }

    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [isMyTurn, showRaise, validActions, onAction]);

  // ── Waiting state (not my turn): same reserved height, different content ──
  if (!isMyTurn) {
    const waitingFor = gameState.players.find(p => p.id === gameState.currentPlayerId);
    // Progress fraction of other player's timer (fills from empty → full as time runs out,
    // inverted so bar drains). 1 = full time left, 0 = expired.
    const timerFrac = otherTotalMs > 0
      ? Math.max(0, Math.min(1, (gameState.actionDeadlineMs - Date.now()) / otherTotalMs))
      : 0;

    return (
      <div className="action-panel action-panel--waiting">
        <div className="action-panel__waiting-inner">
          <span className="action-panel__pulse" aria-hidden="true">
            <span></span><span></span><span></span>
          </span>
          {waitingFor ? (
            <span className="action-panel__waiting-text">
              Waiting for <strong>{waitingFor.name}</strong>
              {otherSecondsLeft > 0 && (
                <>
                  <span className="action-panel__sep">·</span>
                  <span className="action-panel__waiting-timer tabular">{otherSecondsLeft}s</span>
                </>
              )}
            </span>
          ) : (
            <span className="action-panel__waiting-text">Waiting…</span>
          )}
        </div>
        {timerFrac > 0 && (
          <span
            className="action-panel__waiting-bar"
            style={{ width: `${timerFrac * 100}%` }}
          />
        )}
      </div>
    );
  }

  if (showRaise) {
    return (
      <div className="action-panel action-panel--slider">
        <RaiseSlider
          minRaise={minRaise}
          maxRaise={maxRaise}
          pot={gameState.pot}
          potLimit={gameState.potLimit ?? false}
          actionLabel={raiseLabel}
          onConfirm={amount => { setShowRaise(false); onAction('RAISE', amount); }}
          onCancel={() => setShowRaise(false)}
        />
      </div>
    );
  }

  return (
    <div className="action-panel action-panel--active">
      {mySecondsLeft > 0 && (
        <span className="action-panel__my-timer tabular">{mySecondsLeft}s</span>
      )}
      <div className="action-panel__buttons">
        {validActions.includes('FOLD') && (
          <button className="action-btn action-btn--fold" onClick={() => onAction('FOLD')}>
            <span className="action-btn__label">Fold</span>
            <kbd>F</kbd>
          </button>
        )}
        {validActions.includes('CHECK') && (
          <button className="action-btn action-btn--check" onClick={() => onAction('CHECK')}>
            <span className="action-btn__label">Check</span>
            <kbd>C</kbd>
          </button>
        )}
        {validActions.includes('CALL') && (
          <button className="action-btn action-btn--call" onClick={() => onAction('CALL')}>
            <span className="action-btn__label">Call</span>
            <span className="action-btn__amount tabular">{callAmount}</span>
            <kbd>C</kbd>
          </button>
        )}
        {validActions.includes('RAISE') && (
          <button className="action-btn action-btn--raise" onClick={() => setShowRaise(true)}>
            <span className="action-btn__label">{raiseLabel}</span>
            <kbd>{isFirstBet ? 'B' : 'R'}</kbd>
          </button>
        )}
        {validActions.includes('ALL_IN') && (
          <button className="action-btn action-btn--allin" onClick={() => onAction('ALL_IN')}>
            <span className="action-btn__label">All-in</span>
            <span className="action-btn__amount tabular">{myChips}</span>
            <kbd>A</kbd>
          </button>
        )}
      </div>
    </div>
  );
}
