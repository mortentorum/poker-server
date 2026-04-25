import { useState, type FormEvent } from 'react';
import { useAuth } from '../contexts/AuthContext';
import './AuthPages.css';

interface Props {
  onRegister: () => void;
}

export default function LoginPage({ onRegister }: Props) {
  const { login, guestLogin } = useAuth();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [guestName, setGuestName] = useState('');
  const [error, setError]       = useState<string | null>(null);
  const [busy, setBusy]         = useState(false);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (!username.trim() || !password) return;
    setBusy(true);
    setError(null);
    try {
      await login(username.trim(), password);
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Login failed');
    } finally {
      setBusy(false);
    }
  }

  async function handleGuest(e: FormEvent) {
    e.preventDefault();
    if (!guestName.trim()) return;
    setBusy(true);
    setError(null);
    try {
      await guestLogin(guestName.trim());
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Guest login failed');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="auth-page">
      <div className="auth-card">
        <h1 className="auth-title">♠ Alldilus Poker</h1>
        <h2 className="auth-subtitle">Sign in</h2>

        <form onSubmit={handleSubmit} className="auth-form">
          <label className="auth-label">
            Username
            <input
              className="auth-input"
              type="text"
              value={username}
              onChange={e => setUsername(e.target.value)}
              autoComplete="username"
              autoFocus
              disabled={busy}
            />
          </label>

          <label className="auth-label">
            Password
            <input
              className="auth-input"
              type="password"
              value={password}
              onChange={e => setPassword(e.target.value)}
              autoComplete="current-password"
              disabled={busy}
            />
          </label>

          {error && <div className="auth-error">{error}</div>}

          <button className="auth-btn" type="submit" disabled={busy || !username.trim() || !password}>
            {busy ? 'Signing in…' : 'Sign in'}
          </button>
        </form>

        <p className="auth-footer">
          Have an invite code?{' '}
          <button className="auth-link" onClick={onRegister}>
            Register
          </button>
        </p>

        <div className="auth-divider">
          <span>or</span>
        </div>

        <form onSubmit={handleGuest} className="auth-form auth-form--guest">
          <label className="auth-label">
            Display name
            <input
              className="auth-input"
              type="text"
              value={guestName}
              onChange={e => setGuestName(e.target.value)}
              placeholder="Enter a name to play as guest"
              maxLength={20}
              disabled={busy}
            />
          </label>

          <button
            className="auth-btn auth-btn--guest"
            type="submit"
            disabled={busy || !guestName.trim()}
          >
            {busy ? 'Joining…' : 'Play as Guest'}
          </button>
        </form>
      </div>
    </div>
  );
}
