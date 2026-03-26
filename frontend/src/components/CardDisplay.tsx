import type { Card } from '../types/game';
import './CardDisplay.css';

interface Props {
  card?: Card;
  faceDown?: boolean;
}

const SUIT_SYMBOL: Record<string, string> = {
  CLUBS: '♣',
  DIAMONDS: '♦',
  HEARTS: '♥',
  SPADES: '♠',
};

const RANK_LABEL: Record<string, string> = {
  TWO: '2', THREE: '3', FOUR: '4', FIVE: '5', SIX: '6',
  SEVEN: '7', EIGHT: '8', NINE: '9', TEN: '10',
  JACK: 'J', QUEEN: 'Q', KING: 'K', ACE: 'A',
};

const RED_SUITS = new Set(['HEARTS', 'DIAMONDS']);

export default function CardDisplay({ card, faceDown = false }: Props) {
  if (faceDown || !card) {
    return <div className="card card--back" />;
  }

  const rank = RANK_LABEL[card.rank] ?? card.rank;
  const suit = SUIT_SYMBOL[card.suit] ?? card.suit;
  const red  = RED_SUITS.has(card.suit);

  return (
    <div className={`card card--face ${red ? 'card--red' : 'card--black'}`}>
      <span className="card__rank">{rank}</span>
      <span className="card__suit">{suit}</span>
    </div>
  );
}
