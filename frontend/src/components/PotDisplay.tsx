import './PotDisplay.css';

interface Props {
  pot: number;
}

export default function PotDisplay({ pot }: Props) {
  return (
    <div className="pot-display">
      <span className="pot-display__label">POT</span>
      <span className="pot-display__amount">{pot}</span>
    </div>
  );
}
