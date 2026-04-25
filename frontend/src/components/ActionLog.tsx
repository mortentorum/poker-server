import { useEffect, useRef } from 'react';
import type { ActionEvent, ActionLogItem, ActionType, GameStage, HandWinEvent, WinEntry } from '../types/game';
import './ActionLog.css';

interface Props {
  items: ActionLogItem[];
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
  wins: HandWinEvent | null;
}

const STAGE_ORDER: GameStage[] = ['PRE_FLOP', 'FLOP', 'TURN', 'RIVER', 'SHOWDOWN'];

/**
 * Groups log items by hand (descending) → street (play order) for actions, and
 * attaches the HAND_WIN entry to its matching hand.
 */
function groupItems(items: ActionLogItem[]): HandGroup[] {
  const actionsByHand = new Map<number, ActionEvent[]>();
  const winsByHand = new Map<number, HandWinEvent>();

  for (const item of items) {
    if (item.kind === 'action') {
      const bucket = actionsByHand.get(item.event.handNumber) ?? [];
      bucket.push(item.event);
      actionsByHand.set(item.event.handNumber, bucket);
    } else {
      winsByHand.set(item.event.handNumber, item.event);
    }
  }

  const allHandNumbers = new Set<number>([...actionsByHand.keys(), ...winsByHand.keys()]);

  return Array.from(allHandNumbers)
    .sort((a, b) => b - a)
    .map(handNumber => {
      const events = actionsByHand.get(handNumber) ?? [];
      const byStage = new Map<GameStage, ActionEvent[]>();
      for (const ev of events) {
        const bucket = byStage.get(ev.stage) ?? [];
        bucket.push(ev);
        byStage.set(ev.stage, bucket);
      }
      const streets = STAGE_ORDER
        .filter(s => byStage.has(s))
        .map(stage => ({ stage, events: byStage.get(stage)! }));
      return { handNumber, streets, wins: winsByHand.get(handNumber) ?? null };
    });
}

/** Title prefix for a winner slice, e.g. "wins" / "wins high" / "wins low". */
function winPrefix(half: WinEntry['half']): string {
  switch (half) {
    case 'HIGH': return 'wins high';
    case 'LOW':  return 'wins low';
    case 'FOLD': return 'wins';
    case 'POT':  return 'wins';
  }
}

function formatHandLabel(desc: string): string {
  if (!desc) return '';
  return desc.replace(/_/g, ' ').toLowerCase();
}

export default function ActionLog({ items, myId }: Props) {
  const listRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    if (listRef.current) {
      listRef.current.scrollTop = 0;
    }
  }, [items.length]);

  if (items.length === 0) {
    return (
      <div className="action-log">
        <div className="action-log__empty">No actions yet — waiting for the first hand.</div>
      </div>
    );
  }

  const groups = groupItems(items);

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

          {group.wins && group.wins.winners.length > 0 && (
            <div className="action-log__street action-log__street--result">
              <div className="action-log__street-label action-log__street-label--result">Result</div>
              <ul className="action-log__list">
                {group.wins.winners.map((w, i) => (
                  <li
                    key={`${w.playerId}-${w.half}-${i}`}
                    className={`action-log__row action-log__row--win ${w.playerId === myId ? 'action-log__row--me' : ''}`}
                  >
                    <span className="action-log__name">
                      {w.playerId === myId ? 'You' : w.playerName}
                    </span>
                    <span className="action-log__action action-log__action--win">
                      {winPrefix(w.half)}
                    </span>
                    {w.handDescription && (
                      <span className="action-log__hand-rank">{formatHandLabel(w.handDescription)}</span>
                    )}
                    <span className="action-log__amount action-log__amount--win tabular">+{w.amount}</span>
                  </li>
                ))}
              </ul>
            </div>
          )}
        </div>
      ))}
    </div>
  );
}
