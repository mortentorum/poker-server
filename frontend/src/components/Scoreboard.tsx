import type { ScoreEntry } from '../types/game';
import './Scoreboard.css';

interface Props {
  entries: ScoreEntry[];
  myId: string;
  hostPlayerId: string | null;
  isHost: boolean;
  onRebuy: () => void;
  onAssignHost: (targetPlayerId: string) => void;
}

export default function Scoreboard({ entries, myId, hostPlayerId, isHost, onRebuy, onAssignHost }: Props) {
  if (entries.length === 0) return null;

  return (
    <div className="scoreboard">
      <h3 className="scoreboard__title">Scoreboard</h3>
      <table className="scoreboard__table">
        <thead>
          <tr>
            <th className="scoreboard__th scoreboard__th--name">Player</th>
            <th className="scoreboard__th scoreboard__th--num">Chips</th>
            <th className="scoreboard__th scoreboard__th--num">Net</th>
            <th className="scoreboard__th scoreboard__th--action" />
          </tr>
        </thead>
        <tbody>
          {entries.map(entry => {
            const net     = entry.chips - entry.totalBuyins;
            const isMe    = entry.playerId === myId;
            const isEntryHost = entry.playerId === hostPlayerId;
            return (
              <tr
                key={entry.playerId}
                className={`scoreboard__row${isMe ? ' scoreboard__row--me' : ''}${!entry.connected ? ' scoreboard__row--away' : ''}`}
              >
                <td className="scoreboard__td scoreboard__td--name">
                  <span
                    className={`scoreboard__dot ${entry.connected ? 'scoreboard__dot--on' : 'scoreboard__dot--off'}`}
                  />
                  {entry.name}
                  {isMe && <span className="scoreboard__you"> (you)</span>}
                  {isEntryHost && <span className="scoreboard__host-badge" title="Host">★</span>}
                </td>
                <td className="scoreboard__td scoreboard__td--num">{entry.chips}</td>
                <td className={`scoreboard__td scoreboard__td--num ${net >= 0 ? 'scoreboard__net--pos' : 'scoreboard__net--neg'}`}>
                  {net >= 0 ? '+' : ''}{net}
                </td>
                <td className="scoreboard__td scoreboard__td--action">
                  {isMe && entry.canRebuy && (
                    <button className="scoreboard__rebuy-btn" onClick={onRebuy}>
                      Rebuy
                    </button>
                  )}
                  {/* Host can assign host to any other connected player */}
                  {isHost && !isMe && entry.connected && (
                    <button
                      className="scoreboard__make-host-btn"
                      onClick={() => onAssignHost(entry.playerId)}
                      title={`Make ${entry.name} host`}
                    >
                      Make host
                    </button>
                  )}
                </td>
              </tr>
            );
          })}
        </tbody>
      </table>
    </div>
  );
}
