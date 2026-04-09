import type { Card } from '../types/game';
import CardDisplay from './CardDisplay';
import './StarBoardDisplay.css';

interface Props {
  board: (Card | null)[][];  // 3×3 grid; null = undealt
  fourColor?: boolean;
  scale?: number;
}

/**
 * Renders the 3×3 Star variant community card grid.
 *
 * Layout:
 *   [0,0]  [0,1]  [0,2]   ← top row
 *   [1,0]  [1,1]  [1,2]   ← middle row  (centre is [1,1])
 *   [2,0]  [2,1]  [2,2]   ← bottom row
 *
 * Empty cells (null) render as faded placeholders.
 */
export default function StarBoardDisplay({ board, fourColor = false, scale = 1.0 }: Props) {
  const cellSize = Math.round(52 * scale);
  const cellHeight = Math.round(74 * scale);
  const gap = Math.round(6 * scale);

  return (
    <div
      className="star-board"
      style={{ gap: `${gap}px` }}
    >
      {board.map((row, r) =>
        row.map((card, c) => (
          <div
            key={`${r}-${c}`}
            className={`star-board__cell${card === null ? ' star-board__cell--empty' : ''}`}
            style={{ width: `${cellSize}px`, height: `${cellHeight}px` }}
          >
            {card !== null ? (
              <CardDisplay card={card} fourColor={fourColor} scale={scale} />
            ) : (
              <div className="card-placeholder" style={{ width: `${cellSize}px`, height: `${cellHeight}px`, borderRadius: `${Math.round(6 * scale)}px` }} />
            )}
          </div>
        ))
      )}
    </div>
  );
}
