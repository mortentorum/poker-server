import { useState, type FormEvent } from 'react';
import './ChangePasswordModal.css';

interface Props {
  onClose: () => void;
}

export default function ChangePasswordModal({ onClose }: Props) {
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword,     setNewPassword]     = useState('');
  const [confirm,         setConfirm]         = useState('');
  const [error,           setError]           = useState<string | null>(null);
  const [success,         setSuccess]         = useState(false);
  const [busy,            setBusy]            = useState(false);

  async function handleSubmit(e: FormEvent) {
    e.preventDefault();
    if (newPassword !== confirm) {
      setError('New passwords do not match');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const res = await fetch('/api/auth/change-password', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ currentPassword, newPassword }),
      });
      if (!res.ok) {
        const body = await res.json().catch(() => ({})) as { error?: string };
        setError(body.error ?? 'Failed to change password');
        return;
      }
      setSuccess(true);
    } catch {
      setError('Network error');
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="cpw-backdrop" onClick={e => { if (e.target === e.currentTarget) onClose(); }}>
      <div className="cpw-modal">
        <div className="cpw-header">
          <h3 className="cpw-title">Change Password</h3>
          <button className="cpw-close" onClick={onClose}>✕</button>
        </div>

        {success ? (
          <div className="cpw-success">
            <p>Password updated successfully.</p>
            <button className="cpw-btn" onClick={onClose}>Close</button>
          </div>
        ) : (
          <form onSubmit={handleSubmit} className="cpw-form">
            <label className="cpw-label">
              Current password
              <input
                className="cpw-input"
                type="password"
                value={currentPassword}
                onChange={e => setCurrentPassword(e.target.value)}
                autoComplete="current-password"
                autoFocus
                disabled={busy}
              />
            </label>
            <label className="cpw-label">
              New password
              <input
                className="cpw-input"
                type="password"
                value={newPassword}
                onChange={e => setNewPassword(e.target.value)}
                autoComplete="new-password"
                disabled={busy}
              />
            </label>
            <label className="cpw-label">
              Confirm new password
              <input
                className="cpw-input"
                type="password"
                value={confirm}
                onChange={e => setConfirm(e.target.value)}
                autoComplete="new-password"
                disabled={busy}
              />
            </label>

            {error && <div className="cpw-error">{error}</div>}

            <button
              className="cpw-btn"
              type="submit"
              disabled={busy || !currentPassword || !newPassword || !confirm}
            >
              {busy ? 'Saving…' : 'Update password'}
            </button>
          </form>
        )}
      </div>
    </div>
  );
}
