import { useEffect, useRef, useState, useCallback } from 'react';
import './RaiseSlider.css';

interface Props {
  minRaise: number;
  maxRaise: number;
  pot: number;
  potLimit?: boolean;   // when true, "Pot" = maxRaise (the pot-limit cap)
  actionLabel?: string; // "Bet" or "Raise"
  onConfirm: (amount: number) => void;
  onCancel: () => void;
}

export default function RaiseSlider({ minRaise, maxRaise, pot, potLimit = false, actionLabel = 'Raise', onConfirm, onCancel }: Props) {
  const [amount, setAmount] = useState(minRaise);
  // Separate string state so the input is freely editable without jumping
  const [inputStr, setInputStr] = useState(String(minRaise));
  const inputRef = useRef<HTMLInputElement>(null);

  // Auto-focus and select the input so the user can type immediately
  useEffect(() => {
    inputRef.current?.select();
  }, []);

  // Enter confirms; Escape propagates up (ActionPanel handles Escape)
  const handleConfirm = useCallback(() => onConfirm(amount), [onConfirm, amount]);
  useEffect(() => {
    function handleKey(e: KeyboardEvent) {
      if (e.key === 'Enter') { e.preventDefault(); handleConfirm(); }
    }
    window.addEventListener('keydown', handleKey);
    return () => window.removeEventListener('keydown', handleKey);
  }, [handleConfirm]);

  const clamp = (v: number) => Math.max(minRaise, Math.min(maxRaise, v));

  // In pot-limit, maxRaise IS the pot-limit maximum, so "Pot" = maxRaise.
  // In no-limit, "Pot" = the actual pot size and "All-in" = maxRaise.
  const fullPot = potLimit ? maxRaise : clamp(pot);
  const halfPot = potLimit ? clamp(Math.floor(maxRaise / 2)) : clamp(Math.floor(pot / 2));

  function applyPreset(v: number) {
    setAmount(v);
    setInputStr(String(v));
  }

  function handleInputChange(e: React.ChangeEvent<HTMLInputElement>) {
    const raw = e.target.value;
    setInputStr(raw);
    const n = parseInt(raw, 10);
    if (!isNaN(n) && n >= 0) setAmount(clamp(n));
  }

  function handleInputBlur() {
    // Normalise on blur: ensure displayed value matches clamped amount
    setInputStr(String(amount));
  }

  function handleSliderChange(e: React.ChangeEvent<HTMLInputElement>) {
    const v = Number(e.target.value);
    setAmount(v);
    setInputStr(String(v));
  }

  return (
    <div className="raise-slider">
      <input
        ref={inputRef}
        type="number"
        className="raise-slider__amount-input"
        value={inputStr}
        min={minRaise}
        max={maxRaise}
        onChange={handleInputChange}
        onBlur={handleInputBlur}
      />

      <input
        type="range"
        className="raise-slider__input"
        min={minRaise}
        max={maxRaise}
        value={amount}
        onChange={handleSliderChange}
      />

      <div className="raise-slider__presets">
        <button onClick={() => applyPreset(minRaise)}>Min</button>
        <button onClick={() => applyPreset(halfPot)}>½ Pot</button>
        <button onClick={() => applyPreset(fullPot)}>Pot</button>
        <button onClick={() => applyPreset(maxRaise)}>All-in</button>
      </div>

      <div className="raise-slider__actions">
        <button className="raise-slider__cancel" onClick={onCancel}>Cancel</button>
        <button className="raise-slider__confirm" onClick={() => onConfirm(amount)}>
          {actionLabel} to {amount}
        </button>
      </div>
    </div>
  );
}
