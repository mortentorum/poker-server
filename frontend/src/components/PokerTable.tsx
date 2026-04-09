import type { Card, GameState, HandResultMessage } from '../types/game';
import type { ActionType } from '../types/game';
import type { Settings } from '../hooks/useSettings';
import ActionPanel from './ActionPanel';
import CardDisplay, { RANK_LABEL, SUIT_SYMBOL } from './CardDisplay';
import PlayerSeat from './PlayerSeat';
import PotDisplay from './PotDisplay';
import StarBoardDisplay from './StarBoardDisplay';
import './PokerTable.css';

interface Props {
  gameState: GameState;
  myId: string;
  isHost: boolean;
  connectedPlayers: string[];
  lastHandResult: HandResultMessage | null;
  settings: Settings;
  onAction: (action: ActionType, amount?: number) => void;
  onStartHand: () => void;
}

/**
 * Seat positions for up to 8 players arranged around an oval table.
 * Clockwise order (viewed from above): hero at bottom, then proceeding LEFT.
 */
const SEAT_POSITIONS: Array<{ top: string; left: string }> = [
  { top: '82%', left: '50%'  }, // 0 — bottom centre  (hero)
  { top: '70%', left: '18%'  }, // 1 — bottom left
  { top: '40%', left: '8%'   }, // 2 — left
  { top: '10%', left: '25%'  }, // 3 — top left
  { top: '10%', left: '75%'  }, // 4 — top right
  { top: '40%', left: '92%'  }, // 5 — right
  { top: '70%', left: '82%'  }, // 6 — bottom right
  { top: '82%', left: '50%'  }, // 7 — (overflow, same as 0)
];

/** Format the hand rank enum string for display: "TWO_PAIR" → "TWO PAIR" */
function formatRank(rank: string): string {
  return rank.replace(/_/g, ' ');
}

/**
 * Formats up to 5 bestFive cards as compact rank+suit text.
 * Example: [A♥, A♠, K♦, K♣, 7♣] → "A♥ A♠ K♦ K♣ 7♣"
 */
function formatBestFive(cards: Card[]): string {
  return cards
    .map(c => `${RANK_LABEL[c.rank] ?? c.rank}${SUIT_SYMBOL[c.suit] ?? c.suit}`)
    .join(' ');
}

/**
 * Friendly label for the current hand indicator.
 *
 * Backend convention:
 *   myCurrentLowHand === null/undefined → not a hi-lo game → show high hand only
 *   myCurrentLowHand === ""             → hi-lo game, no qualifying low
 *   myCurrentLowHand === "A-2-3-4-6"   → hi-lo game with qualifying low
 */
function formatCurrentHand(highHand: string | undefined | null, lowHand: string | undefined | null): string | null {
  if (!highHand) return null;
  const high = formatRank(highHand);
  if (lowHand === null || lowHand === undefined) {
    // High-only game — never show "No low"
    return high;
  }
  // Hi-Lo game
  const lowPart = lowHand !== '' ? `Low: ${lowHand}` : 'No low';
  return `${high} · ${lowPart}`;
}

export default function PokerTable({
  gameState,
  myId,
  isHost,
  connectedPlayers,
  lastHandResult,
  settings,
  onAction,
  onStartHand,
}: Props) {
  const handInProgress =
    gameState.stage !== 'SHOWDOWN' && gameState.handNumber > 0;
  const waitingToStart = gameState.handNumber === 0;
  const isShowdown = gameState.stage === 'SHOWDOWN';

  // Find my seat index from the player list
  const myIndex = gameState.players.findIndex(p => p.id === myId);

  const { fourColorDeck: fourColor, showCurrentHand, cardScale } = settings;
  const scale = cardScale ?? 1.0;

  // Current hand label shown near my hole cards
  const currentHandLabel = (handInProgress && showCurrentHand)
    ? formatCurrentHand(gameState.myCurrentHighHand, gameState.myCurrentLowHand)
    : null;

  return (
    <div className="table-wrapper">
      {/* ── Table felt ─────────────────────────────────────────────────── */}
      <div className="table-felt">

        {/* ── Player seats ────────────────────────────────────────────── */}
        {gameState.players.map((player, idx) => {
          // Rotate so the current player always appears at seat 0 (bottom centre)
          const rotated = (idx - myIndex + gameState.players.length) % gameState.players.length;
          const pos = SEAT_POSITIONS[rotated % SEAT_POSITIONS.length];
          const isDealer = idx === gameState.dealerSeatIndex;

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
                connected={connectedPlayers.includes(player.name)}
                lastAction={handInProgress ? gameState.lastActions[player.id] : undefined}
                actionDeadlineMs={player.id === gameState.currentPlayerId ? gameState.actionDeadlineMs : 0}
                handDescription={
                  (isShowdown || lastHandResult != null) && lastHandResult?.hands[player.name]
                    ? lastHandResult.hands[player.name]
                    : undefined
                }
                fourColor={fourColor}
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

          {/* Community cards — grid for Star, linear row for all other variants */}
          {gameState.starBoard ? (
            <StarBoardDisplay board={gameState.starBoard} fourColor={fourColor} scale={scale} />
          ) : (
            <div className="community-cards">
              {gameState.communityCards.map((card, i) => (
                <CardDisplay key={i} card={card} fourColor={fourColor} scale={scale} />
              ))}
              {Array.from({ length: Math.max(0, 5 - gameState.communityCards.length) }).map(
                (_, i) => (
                  <div key={`ph-${i}`} className="card-placeholder" />
                ),
              )}
            </div>
          )}

          {/* Pot — always shown once a hand has started */}
          {gameState.handNumber > 0 && <PotDisplay pot={gameState.pot} />}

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
              {/* Hi-Lo split display */}
              {lastHandResult.highWinners.length > 0 && lastHandResult.lowWinners.length > 0 ? (
                <>
                  <div className="winner-banner__hilo-row">
                    <span className="winner-banner__hilo-label">High:</span>
                    {lastHandResult.highWinners.map(w => (
                      <span key={w.playerName} className="winner-banner__hilo-winner">
                        {w.playerName} ({formatRank(w.hand)}) +{w.chips}
                      </span>
                    ))}
                  </div>
                  <div className="winner-banner__hilo-row">
                    <span className="winner-banner__hilo-label">Low:</span>
                    {lastHandResult.lowWinners.map(w => (
                      <span key={w.playerName} className="winner-banner__hilo-winner">
                        {w.playerName} ({w.hand}) +{w.chips}
                      </span>
                    ))}
                  </div>
                  <div className="winner-banner__pot">{lastHandResult.pot} chips</div>
                  {/* Per-player best-five cards */}
                  {lastHandResult.handCards && Object.keys(lastHandResult.handCards).length > 0 && (
                    <div className="winner-banner__hands">
                      {Object.entries(lastHandResult.handCards).map(([name, cards]) => (
                        <span key={name} className="winner-banner__hand">
                          {name}: {lastHandResult.hands[name] ? formatRank(lastHandResult.hands[name]) : ''}
                          {' '}
                          <span className="winner-banner__cards">{formatBestFive(cards)}</span>
                        </span>
                      ))}
                    </div>
                  )}
                </>
              ) : lastHandResult.noLowQualified && lastHandResult.highWinners.length > 0 ? (
                <>
                  <div className="winner-banner__title">
                    {lastHandResult.highWinners.map(w => w.playerName).join(' & ')} win
                    {' '}<span className="winner-banner__pot">{lastHandResult.pot} chips</span>
                  </div>
                  <div className="winner-banner__note">No qualifying low</div>
                  {Object.entries(lastHandResult.hands).length > 0 && (
                    <div className="winner-banner__hands">
                      {Object.entries(lastHandResult.hands).map(([name, rank]) => (
                        <span key={name} className="winner-banner__hand">
                          {name}: {formatRank(rank)}
                          {lastHandResult.handCards?.[name] && (
                            <> <span className="winner-banner__cards">{formatBestFive(lastHandResult.handCards[name])}</span></>
                          )}
                        </span>
                      ))}
                    </div>
                  )}
                </>
              ) : (
                /* Standard high-only display */
                <>
                  <div className="winner-banner__title">
                    {lastHandResult.winners.join(' & ')} win{lastHandResult.winners.length === 1 ? 's' : ''}
                    {' '}
                    <span className="winner-banner__pot">{lastHandResult.pot} chips</span>
                  </div>
                  {Object.entries(lastHandResult.hands).length > 0 && (
                    <div className="winner-banner__hands">
                      {Object.entries(lastHandResult.hands).map(([name, rank]) => (
                        <span key={name} className="winner-banner__hand">
                          {name}: {formatRank(rank)}
                          {lastHandResult.handCards?.[name] && (
                            <> <span className="winner-banner__cards">{formatBestFive(lastHandResult.handCards[name])}</span></>
                          )}
                        </span>
                      ))}
                    </div>
                  )}
                </>
              )}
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
            {/* Current best hand indicator — sits above the cards */}
            {currentHandLabel && (
              <div className="my-current-hand">{currentHandLabel}</div>
            )}
            <div className="my-hole-cards__row">
              {gameState.myHoleCards.map((card, i) => (
                <CardDisplay key={i} card={card} fourColor={fourColor} scale={scale} />
              ))}
            </div>
          </div>
        )}
      </div>

      {/* ── Action panel (outside the felt) ─────────────────────────────── */}
      <ActionPanel gameState={gameState} myId={myId} onAction={onAction} />
    </div>
  );
}
