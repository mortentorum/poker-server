import type { GameState } from '../types/game';
import type { ActionType } from '../types/game';
import ActionPanel from './ActionPanel';
import CardDisplay from './CardDisplay';
import PlayerSeat from './PlayerSeat';
import PotDisplay from './PotDisplay';
import './PokerTable.css';

interface Props {
  gameState: GameState;
  myId: string;
  isHost: boolean;
  lastHandResult: { winners: string[]; hands: Record<string, string> } | null;
  onAction: (action: ActionType, amount?: number) => void;
  onStartHand: () => void;
}

/**
 * Seat positions for up to 8 players arranged around an oval table.
 * Values are CSS { top, left } percentages relative to the table container.
 */
const SEAT_POSITIONS: Array<{ top: string; left: string }> = [
  { top: '82%', left: '50%'  }, // 0 — bottom centre  (hero)
  { top: '70%', left: '82%'  }, // 1 — bottom right
  { top: '40%', left: '92%'  }, // 2 — right
  { top: '10%', left: '75%'  }, // 3 — top right
  { top: '10%', left: '25%'  }, // 4 — top left
  { top: '40%', left: '8%'   }, // 5 — left
  { top: '70%', left: '18%'  }, // 6 — bottom left
  { top: '82%', left: '50%'  }, // 7 — (overflow, same as 0)
];

export default function PokerTable({
  gameState,
  myId,
  isHost,
  lastHandResult,
  onAction,
  onStartHand,
}: Props) {
  const handInProgress =
    gameState.stage !== 'SHOWDOWN' && gameState.handNumber > 0;
  const waitingToStart = gameState.handNumber === 0;
  const isShowdown = gameState.stage === 'SHOWDOWN';

  // Find my seat index from the player list
  const myIndex = gameState.players.findIndex(p => p.id === myId);

  return (
    <div className="table-wrapper">
      {/* ── Table felt ─────────────────────────────────────────────────── */}
      <div className="table-felt">

        {/* ── Player seats ────────────────────────────────────────────── */}
        {gameState.players.map((player, idx) => {
          const pos = SEAT_POSITIONS[idx % SEAT_POSITIONS.length];
          // Simple dealer detection: first non-folded player after hypothetical
          // dealer.  For now mark seat 0 as dealer on hand 1, rotates each hand.
          const isDealer = idx === (gameState.handNumber - 1) % gameState.players.length;

          return (
            <div
              key={player.id}
              className="seat-anchor"
              style={{ top: pos.top, left: pos.left }}
            >
              <PlayerSeat
                player={player}
                isCurrentTurn={player.id === gameState.currentPlayerId}
                isMe={player.id === myId}
                isDealer={isDealer && handInProgress}
                handDescription={
                  isShowdown && lastHandResult?.hands[player.name]
                    ? lastHandResult.hands[player.name]
                    : undefined
                }
              />
            </div>
          );
        })}

        {/* ── Centre: community cards + pot + controls ─────────────────── */}
        <div className="table-centre">
          {/* Stage label */}
          {gameState.handNumber > 0 && (
            <div className="stage-label">{gameState.stage.replace('_', ' ')}</div>
          )}

          {/* Community cards */}
          <div className="community-cards">
            {gameState.communityCards.map((card, i) => (
              <CardDisplay key={i} card={card} />
            ))}
            {/* Placeholders */}
            {Array.from({ length: Math.max(0, 5 - gameState.communityCards.length) }).map(
              (_, i) => (
                <div key={`ph-${i}`} className="card-placeholder" />
              ),
            )}
          </div>

          {/* Pot */}
          {gameState.pot > 0 && <PotDisplay pot={gameState.pot} />}

          {/* Start hand / winner banner */}
          {waitingToStart || (!handInProgress && !isShowdown) ? (
            isHost ? (
              <button className="start-btn" onClick={onStartHand}>
                Start hand
              </button>
            ) : (
              <div className="waiting-msg">Waiting for host to start…</div>
            )
          ) : null}

          {isShowdown && lastHandResult && (
            <div className="winner-banner">
              🏆 {lastHandResult.winners.join(', ')} wins!
              {isHost && (
                <button className="start-btn start-btn--next" onClick={onStartHand}>
                  Next hand
                </button>
              )}
            </div>
          )}
        </div>

        {/* ── My hole cards (larger display at the bottom) ──────────────── */}
        {myIndex >= 0 && gameState.myHoleCards.length > 0 && (
          <div className="my-hole-cards">
            {gameState.myHoleCards.map((card, i) => (
              <CardDisplay key={i} card={card} />
            ))}
          </div>
        )}
      </div>

      {/* ── Action panel (outside the felt) ─────────────────────────────── */}
      <ActionPanel gameState={gameState} myId={myId} onAction={onAction} />
    </div>
  );
}
