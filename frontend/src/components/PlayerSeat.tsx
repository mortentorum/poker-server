import type { PlayerView } from '../types/game';
import CardDisplay from './CardDisplay';
import './PlayerSeat.css';

interface Props {
  player: PlayerView;
  isCurrentTurn: boolean;
  isMe: boolean;
  isDealer?: boolean;
  handDescription?: string; // shown at showdown
}

export default function PlayerSeat({
  player,
  isCurrentTurn,
  isMe,
  isDealer = false,
  handDescription,
}: Props) {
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
      // Show own cards face-up
      return (
        <div className="player-seat__cards">
          {player.holeCards.map((c, i) => (
            <CardDisplay key={i} card={c} faceDown={false} />
          ))}
        </div>
      );
    }

    if (!isMe && player.holeCards.length > 0) {
      // Showdown: reveal opponent cards
      return (
        <div className="player-seat__cards">
          {player.holeCards.map((c, i) => (
            <CardDisplay key={i} card={c} faceDown={false} />
          ))}
        </div>
      );
    }

    if (!isMe && player.cardCount > 0) {
      // Opponent cards hidden — show backs
      return (
        <div className="player-seat__cards">
          {Array.from({ length: player.cardCount }).map((_, i) => (
            <CardDisplay key={i} faceDown />
          ))}
        </div>
      );
    }

    return null;
  };

  return (
    <div className={classes}>
      {isDealer && <span className="dealer-button">D</span>}

      <div className="player-seat__info">
        <span className="player-seat__name">{player.name}{isMe ? ' (you)' : ''}</span>
        <span className="player-seat__chips">{player.chips} chips</span>
        {player.currentBet > 0 && (
          <span className="player-seat__bet">bet: {player.currentBet}</span>
        )}
      </div>

      {renderCards()}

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
