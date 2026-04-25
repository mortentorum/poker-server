import type { Card } from '../types/game';
import './CardDisplay.css';

interface Props {
  card?: Card;
  faceDown?: boolean;
  fourColor?: boolean;
  scale?: number; // default 1.0 — scales width, height, font-size proportionally
}

export const SUIT_SYMBOL: Record<string, string> = {
  CLUBS: '♣',
  DIAMONDS: '♦',
  HEARTS: '♥',
  SPADES: '♠',
};

export const RANK_LABEL: Record<string, string> = {
  TWO: '2', THREE: '3', FOUR: '4', FIVE: '5', SIX: '6',
  SEVEN: '7', EIGHT: '8', NINE: '9', TEN: '10',
  JACK: 'J', QUEEN: 'Q', KING: 'K', ACE: 'A',
};

/** Standard two-colour: hearts + diamonds are red, clubs + spades are black. */
const STANDARD_COLOR: Record<string, string> = {
  CLUBS: 'card--black', DIAMONDS: 'card--red', HEARTS: 'card--red', SPADES: 'card--black',
};

/** Four-colour: hearts = red, diamonds = blue, clubs = green, spades = black. */
const FOUR_COLOR: Record<string, string> = {
  CLUBS: 'card--green', DIAMONDS: 'card--blue', HEARTS: 'card--red', SPADES: 'card--black',
};

/**
 * Corner indices become illegible at small scales. Below this threshold we
 * render the compact (stacked rank+suit centered) layout instead.
 */
const COMPACT_THRESHOLD = 0.72;

export default function CardDisplay({ card, faceDown = false, fourColor = false, scale }: Props) {
  const s = scale ?? 1.0;
  const sizeStyle = s !== 1.0 ? {
    width:        `${Math.round(52 * s)}px`,
    height:       `${Math.round(74 * s)}px`,
    fontSize:     `${s}em`,
    borderRadius: `${Math.round(4 * s)}px`,
  } : undefined;

  if (faceDown || !card) {
    return <div className="card card--back" style={sizeStyle} />;
  }

  const rank     = RANK_LABEL[card.rank] ?? card.rank;
  const suit     = SUIT_SYMBOL[card.suit] ?? card.suit;
  const colorMap = fourColor ? FOUR_COLOR : STANDARD_COLOR;
  const colorCls = colorMap[card.suit] ?? 'card--black';
  const compact  = s < COMPACT_THRESHOLD;
  const compactCls = compact ? 'card--compact' : '';

  return (
    <div className={`card card--face ${colorCls} ${compactCls}`} style={sizeStyle}>
      {!compact && (
        <>
          <span className="card__corner card__corner--tl">
            <span className="card__rank">{rank}</span>
            <span className="card__suit">{suit}</span>
          </span>
          <span className="card__corner card__corner--br">
            <span className="card__rank">{rank}</span>
            <span className="card__suit">{suit}</span>
          </span>
        </>
      )}
      <span className="card__center">
        {compact ? (
          <>
            <span className="card__rank">{rank}</span>
            <span className="card__suit">{suit}</span>
          </>
        ) : (
          <span className="card__suit">{suit}</span>
        )}
      </span>
    </div>
  );
}
