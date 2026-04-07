import { useState, type FormEvent } from 'react';
import { useAuth } from '../contexts/AuthContext';
import type { PlayerInfo } from '../types/game';
import './AuthPages.css';

interface Props {
  onLogin: () => void;
}

export default function RegisterPage({ onLogin }: Props) {
  const { setPlayer } = useAuth();
  const [inviteCode,   setInviteCode]   = useState('');
  const [username,     setUsername]     = useState('');
  const [displayName,  setDisplayName]  = useState('');
  const [password,     setPassword]     = useState('');
  const [confirm,      setConfirm]      = useState('');
  const [error,        setError]        = useState<string | null>(null);
  const [busy,         setBusy]         = useState(false);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    setError(null);

    if (!inviteCode.trim() || !username.trim() || !displayName.trim() || !password) {
      setError('All fields are required');
      return;
    }
    if (password !== confirm) {
      setError('Passwords do not match');
      return;
    }
    if (password.length < 6) {
      setError('Password must be at least 6 characters');
      return;
    }

    setBusy(true);
    try {
      const res = await fetch('/api/auth/register', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          inviteCode: inviteCode.trim().toUpperCase(),
          username:    username.trim(),
          displayName: displayName.trim(),
          password,
        }),
      });
      if (!res.ok) {
        const body = await res.json().catch(() => ({})) as { error?: string };
        setError(body.error ?? 'Registration failed');
        return;
      }
      const info = await res.json() as PlayerInfo;
      setPlayer(info); // auto-login: store player and transition to app
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Registration failed');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="auth-page">
      <div className="auth-card">
        <h1 className="auth-title">♠ Poker</h1>
        <h2 className="auth-subtitle">Create account</h2>

        <form onSubmit={handleSubmit} className="auth-form">
          <label className="auth-label">
            Invite code
            <input
              className="auth-input auth-input--mono"
              type="text"
              value={inviteCode}
              onChange={e => setInviteCode(e.target.value.toUpperCase())}
              placeholder="XXXX-XXXX"
              maxLength={8}
              autoFocus
              disabled={busy}
            />
          </label>

          <label className="auth-label">
            Username
            <input
              className="auth-input"
              type="text"
              value={username}
              onChange={e => setUsername(e.target.value)}
              maxLength={30}
              autoComplete="username"
              disabled={busy}
            />
          </label>

          <label className="auth-label">
            Display name <span className="auth-hint">(shown at the table)</span>
            <input
              className="auth-input"
              type="text"
              value={displayName}
              onChange={e => setDisplayName(e.target.value)}
              maxLength={20}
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
              autoComplete="new-password"
              disabled={busy}
            />
          </label>

          <label className="auth-label">
            Confirm password
            <input
              className="auth-input"
              type="password"
              value={confirm}
              onChange={e => setConfirm(e.target.value)}
              autoComplete="new-password"
              disabled={busy}
            />
          </label>

          {error && <div className="auth-error">{error}</div>}

          <button
            className="auth-btn"
            type="submit"
            disabled={busy || !inviteCode.trim() || !username.trim()
              || !displayName.trim() || !password || !confirm}
          >
            {busy ? 'Creating account…' : 'Create account'}
          </button>
        </form>

        <p className="auth-footer">
          Already have an account?{' '}
          <button className="auth-link" onClick={onLogin}>
            Sign in
          </button>
        </p>
      </div>
    </div>
  );
}
