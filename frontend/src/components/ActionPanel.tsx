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

  if (!isMyTurn) {
    const waitingFor = gameState.players.find(p => p.id === gameState.currentPlayerId);
    return (
      <div className="action-panel action-panel--waiting">
        {waitingFor
          ? <span>Waiting for <strong>{waitingFor.name}</strong>…</span>
          : <span>Waiting…</span>}
      </div>
    );
  }

  if (showRaise) {
    return (
      <div className="action-panel">
        <RaiseSlider
          minRaise={minRaise}
          maxRaise={maxRaise}
          pot={gameState.pot}
          actionLabel={raiseLabel}
          onConfirm={amount => { setShowRaise(false); onAction('RAISE', amount); }}
          onCancel={() => setShowRaise(false)}
        />
      </div>
    );
  }

  return (
    <div className="action-panel">
      {mySecondsLeft > 0 && (
        <span className="action-panel__timer">Your turn: {mySecondsLeft}s</span>
      )}
      {validActions.includes('FOLD') && (
        <button className="action-btn action-btn--fold" onClick={() => onAction('FOLD')}>
          Fold
        </button>
      )}
      {validActions.includes('CHECK') && (
        <button className="action-btn action-btn--check" onClick={() => onAction('CHECK')}>
          Check
        </button>
      )}
      {validActions.includes('CALL') && (
        <button className="action-btn action-btn--call" onClick={() => onAction('CALL')}>
          Call ({callAmount})
        </button>
      )}
      {validActions.includes('RAISE') && (
        <button className="action-btn action-btn--raise" onClick={() => setShowRaise(true)}>
          {raiseLabel}
        </button>
      )}
      {validActions.includes('ALL_IN') && (
        <button className="action-btn action-btn--allin" onClick={() => onAction('ALL_IN')}>
          All-in ({myChips})
        </button>
      )}
    </div>
  );
}
