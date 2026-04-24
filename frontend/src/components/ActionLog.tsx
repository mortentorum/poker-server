import { useEffect, useRef } from 'react';
import type { ActionEvent, ActionType, GameStage } from '../types/game';
import './ActionLog.css';

interface Props {
  events: ActionEvent[];
  myId: string;
}

const STAGE_LABEL: Record<GameStage, string> = {
  PRE_FLOP: 'Pre-flop',
  FLOP:     'Flop',
  TURN:     'Turn',
  RIVER:    'River',
  SHOWDOWN: 'Showdown',
};

const ACTION_LABEL: Record<ActionType, string> = {
  FOLD:   'folds',
  CHECK:  'checks',
  CALL:   'calls',
  RAISE:  'raises to',
  ALL_IN: 'all-in',
};

/** Pill colour class per action — matches the ActionPanel button palette. */
const ACTION_CLASS: Record<ActionType, string> = {
  FOLD:   'action-log__action--fold',
  CHECK:  'action-log__action--check',
  CALL:   'action-log__action--call',
  RAISE:  'action-log__action--raise',
  ALL_IN: 'action-log__action--allin',
};

interface StreetGroup {
  stage: GameStage;
  events: ActionEvent[];
}

interface HandGroup {
  handNumber: number;
  streets: StreetGroup[];
}

/**
 * Groups events first by hand number (descending — newest hand at top),
 * then by street within each hand (in play order).
 */
function groupEvents(events: ActionEvent[]): HandGroup[] {
  const byHand = new Map<number, ActionEvent[]>();
  for (const ev of events) {
    const bucket = byHand.get(ev.handNumber) ?? [];
    bucket.push(ev);
    byHand.set(ev.handNumber, bucket);
  }

  const stageOrder: GameStage[] = ['PRE_FLOP', 'FLOP', 'TURN', 'RIVER', 'SHOWDOWN'];

  return Array.from(byHand.entries())
    .sort((a, b) => b[0] - a[0])
    .map(([handNumber, evs]) => {
      const byStage = new Map<GameStage, ActionEvent[]>();
      for (const ev of evs) {
        const bucket = byStage.get(ev.stage) ?? [];
        bucket.push(ev);
        byStage.set(ev.stage, bucket);
      }
      const streets = stageOrder
        .filter(s => byStage.has(s))
        .map(stage => ({ stage, events: byStage.get(stage)! }));
      return { handNumber, streets };
    });
}

export default function ActionLog({ events, myId }: Props) {
  const listRef = useRef<HTMLDivElement>(null);

  // Auto-scroll to top when a new event arrives (newest hand + newest street at top,
  // but newest event within an open street is at the bottom of that street block).
  // We scroll to top so the most recent hand is always visible.
  useEffect(() => {
    if (listRef.current) {
      listRef.current.scrollTop = 0;
    }
  }, [events.length]);

  if (events.length === 0) {
    return (
      <div className="action-log">
        <div className="action-log__empty">No actions yet — waiting for the first hand.</div>
      </div>
    );
  }

  const groups = groupEvents(events);

  return (
    <div className="action-log" ref={listRef}>
      {groups.map(group => (
        <div key={group.handNumber} className="action-log__hand">
          <div className="action-log__hand-header">
            <span className="action-log__hand-title">Hand #{group.handNumber}</span>
          </div>
          {group.streets.map(street => (
            <div key={street.stage} className="action-log__street">
              <div className="action-log__street-label">{STAGE_LABEL[street.stage]}</div>
              <ul className="action-log__list">
                {street.events.map((ev, i) => (
                  <li
                    key={`${ev.timestamp}-${i}`}
                    className={`action-log__row ${ev.playerId === myId ? 'action-log__row--me' : ''}`}
                  >
                    <span className="action-log__name">
                      {ev.playerId === myId ? 'You' : ev.playerName}
                    </span>
                    <span className={`action-log__action ${ACTION_CLASS[ev.action]}`}>
                      {ACTION_LABEL[ev.action]}
                    </span>
                    {(ev.action === 'RAISE' || ev.action === 'CALL') && ev.amount > 0 && (
                      <span className="action-log__amount tabular">{ev.amount}</span>
                    )}
                    {ev.action === 'CALL' && ev.amount === 0 && (
                      <span className="action-log__amount tabular">{ev.streetBetAfter}</span>
                    )}
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>
      ))}
    </div>
  );
}
