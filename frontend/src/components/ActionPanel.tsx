import { useState } from 'react';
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

  const isMyTurn = gameState.currentPlayerId === myId;
  const validActions = gameState.validActions;

  const me = gameState.players.find(p => p.id === myId);
  const myChips = me?.chips ?? 0;

  // Minimum raise = big blind (simplification: use current bet or a sensible floor)
  // The server enforces the real minimum; we just give a reasonable slider floor.
  const currentBet = Math.max(...gameState.players.map(p => p.currentBet), 0);
  const minRaise = currentBet > 0 ? currentBet * 2 : Math.max(2, Math.floor(gameState.pot * 0.5));
  const maxRaise = myChips + currentBet; // total bet level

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
          onConfirm={amount => { setShowRaise(false); onAction('RAISE', amount); }}
          onCancel={() => setShowRaise(false)}
        />
      </div>
    );
  }

  return (
    <div className="action-panel">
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
          Call
        </button>
      )}
      {validActions.includes('RAISE') && (
        <button className="action-btn action-btn--raise" onClick={() => setShowRaise(true)}>
          Raise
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
