import { useState } from 'react';
import './RaiseSlider.css';

interface Props {
  minRaise: number;
  maxRaise: number;
  pot: number;
  onConfirm: (amount: number) => void;
  onCancel: () => void;
}

export default function RaiseSlider({ minRaise, maxRaise, pot, onConfirm, onCancel }: Props) {
  const [amount, setAmount] = useState(minRaise);

  const clamp = (v: number) => Math.max(minRaise, Math.min(maxRaise, v));

  const halfPot  = clamp(Math.floor(pot / 2));
  const fullPot  = clamp(pot);

  return (
    <div className="raise-slider">
      <div className="raise-slider__amount">{amount}</div>

      <input
        type="range"
        className="raise-slider__input"
        min={minRaise}
        max={maxRaise}
        value={amount}
        onChange={e => setAmount(Number(e.target.value))}
      />

      <div className="raise-slider__presets">
        <button onClick={() => setAmount(minRaise)}>Min</button>
        <button onClick={() => setAmount(halfPot)}>½ Pot</button>
        <button onClick={() => setAmount(fullPot)}>Pot</button>
        <button onClick={() => setAmount(maxRaise)}>All-in</button>
      </div>

      <div className="raise-slider__actions">
        <button className="raise-slider__cancel" onClick={onCancel}>Cancel</button>
        <button className="raise-slider__confirm" onClick={() => onConfirm(amount)}>
          Raise to {amount}
        </button>
      </div>
    </div>
  );
}
