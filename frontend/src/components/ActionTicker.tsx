import { useMemo } from 'react';
import type { ActionLogItem, ActionType, GameStage } from '../types/game';
import './ActionTicker.css';

interface Props {
  items: ActionLogItem[];
  currentHand: number;
  currentStage: GameStage;
  myId: string;
}

const ACTION_LABEL: Record<ActionType, string> = {
  FOLD:   'fold',
  CHECK:  'check',
  CALL:   'call',
  RAISE:  'raise',
  ALL_IN: 'all-in',
};

const ACTION_CLASS: Record<ActionType, string> = {
  FOLD:   'action-ticker__chip--fold',
  CHECK:  'action-ticker__chip--check',
  CALL:   'action-ticker__chip--call',
  RAISE:  'action-ticker__chip--raise',
  ALL_IN: 'action-ticker__chip--allin',
};

/**
 * A compact horizontal strip showing the current street's actions in play
 * order. Lives just above the action panel. When a new street starts, it
 * clears (the ticker always reflects "this street").
 */
export default function ActionTicker({ items, currentHand, currentStage, myId }: Props) {
  const streetEvents = useMemo(
    () => items
      .filter(it => it.kind === 'action')
      .map(it => it.event)
      .filter(e => e.handNumber === currentHand && e.stage === currentStage),
    [items, currentHand, currentStage],
  );

  if (streetEvents.length === 0) {
    return (
      <div className="action-ticker action-ticker--empty">
        <span className="action-ticker__stage">{stageLabel(currentStage)}</span>
      </div>
    );
  }

  return (
    <div className="action-ticker">
      <span className="action-ticker__stage">{stageLabel(currentStage)}</span>
      <div className="action-ticker__list">
        {streetEvents.map((ev, i) => (
          <span
            key={`${ev.timestamp}-${i}`}
            className={`action-ticker__chip ${ACTION_CLASS[ev.action]} ${ev.playerId === myId ? 'action-ticker__chip--me' : ''}`}
            title={`${ev.playerName} ${ACTION_LABEL[ev.action]}${ev.amount > 0 ? ` ${ev.amount}` : ''}`}
          >
            <span className="action-ticker__chip-name">
              {ev.playerId === myId ? 'You' : firstWord(ev.playerName)}
            </span>
            <span className="action-ticker__chip-action">{ACTION_LABEL[ev.action]}</span>
            {ev.action === 'RAISE' && ev.amount > 0 && (
              <span className="action-ticker__chip-amount tabular">{ev.amount}</span>
            )}
          </span>
        ))}
      </div>
    </div>
  );
}

function stageLabel(stage: GameStage): string {
  switch (stage) {
    case 'PRE_FLOP': return 'Pre-flop';
    case 'FLOP':     return 'Flop';
    case 'TURN':     return 'Turn';
    case 'RIVER':    return 'River';
    case 'SHOWDOWN': return 'Showdown';
  }
}

function firstWord(name: string): string {
  const trimmed = name.trim();
  const space = trimmed.indexOf(' ');
  return space > 0 ? trimmed.slice(0, space) : trimmed;
}
