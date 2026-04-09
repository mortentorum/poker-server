import { useEffect, useState, type FormEvent } from 'react';
import './AdminPanel.css';

interface InviteCode {
  id: string;
  code: string;
  used: boolean;
  usedByUsername: string | null;
  createdAt: string;
  usedAt: string | null;
}

interface PlayerSummary {
  id: string;
  username: string;
  displayName: string;
  role: string;
  createdAt: string;
  lastLoginAt: string | null;
}

export default function AdminPanel() {
  const [codes,        setCodes]        = useState<InviteCode[]>([]);
  const [players,      setPlayers]      = useState<PlayerSummary[]>([]);
  const [genCount,     setGenCount]     = useState(1);
  const [busy,         setBusy]         = useState(false);
  const [error,        setError]        = useState<string | null>(null);
  const [copied,       setCopied]       = useState<string | null>(null);
  const [resetTarget,  setResetTarget]  = useState<string | null>(null); // player id with open reset form
  const [resetPw,      setResetPw]      = useState('');
  const [resetBusy,    setResetBusy]    = useState(false);
  const [resetError,   setResetError]   = useState<string | null>(null);
  const [resetDone,    setResetDone]    = useState<string | null>(null); // player id that was just reset

  useEffect(() => {
    void fetchCodes();
    void fetchPlayers();
  }, []);

  async function fetchCodes() {
    const res = await fetch('/api/admin/invite-codes', { credentials: 'include' });
    if (res.ok) setCodes(await res.json() as InviteCode[]);
  }

  async function fetchPlayers() {
    const res = await fetch('/api/admin/players', { credentials: 'include' });
    if (res.ok) setPlayers(await res.json() as PlayerSummary[]);
  }

  async function generateCodes() {
    setBusy(true);
    setError(null);
    try {
      const res = await fetch('/api/admin/invite-codes/generate', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ count: genCount }),
      });
      if (!res.ok) {
        const body = await res.json() as { error?: string };
        setError(body.error ?? 'Failed to generate codes');
        return;
      }
      await fetchCodes();
    } catch (e) {
      setError(String(e));
    } finally {
      setBusy(false);
    }
  }

  function openReset(playerId: string) {
    setResetTarget(playerId);
    setResetPw('');
    setResetError(null);
    setResetDone(null);
  }

  function cancelReset() {
    setResetTarget(null);
    setResetPw('');
    setResetError(null);
  }

  async function submitReset(e: FormEvent, playerId: string) {
    e.preventDefault();
    setResetBusy(true);
    setResetError(null);
    try {
      const res = await fetch(`/api/admin/players/${playerId}/reset-password`, {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ newPassword: resetPw }),
      });
      if (!res.ok) {
        const body = await res.json().catch(() => ({})) as { error?: string };
        setResetError(body.error ?? 'Failed to reset password');
        return;
      }
      setResetTarget(null);
      setResetDone(playerId);
      setTimeout(() => setResetDone(null), 3000);
    } catch {
      setResetError('Network error');
    } finally {
      setResetBusy(false);
    }
  }

  async function deleteCode(id: string) {
    const res = await fetch(`/api/admin/invite-codes/${id}`, {
      method: 'DELETE',
      credentials: 'include',
    });
    if (res.ok) void fetchCodes();
  }

  function copyCode(code: string) {
    void navigator.clipboard.writeText(code).then(() => {
      setCopied(code);
      setTimeout(() => setCopied(null), 1500);
    });
  }

  const unusedCodes = codes.filter(c => !c.used);
  const usedCodes   = codes.filter(c => c.used);

  return (
    <div className="admin-panel">
      <h2 className="admin-panel__title">Admin Panel</h2>

      {/* ── Invite codes ─────────────────────────────────────────────────── */}
      <section className="admin-section">
        <h3 className="admin-section__title">Invite Codes</h3>

        <div className="admin-generate">
          <label className="admin-generate__label">
            Generate
            <input
              type="number"
              className="admin-generate__count"
              value={genCount}
              min={1}
              max={20}
              onChange={e => setGenCount(Number(e.target.value))}
            />
            code{genCount !== 1 ? 's' : ''}
          </label>
          <button className="admin-btn" onClick={generateCodes} disabled={busy}>
            {busy ? 'Generating…' : 'Generate'}
          </button>
        </div>

        {error && <div className="admin-error">{error}</div>}

        {unusedCodes.length > 0 && (
          <div className="admin-codes">
            <div className="admin-codes__header">
              Unused ({unusedCodes.length})
            </div>
            {unusedCodes.map(c => (
              <div key={c.id} className="admin-code-row">
                <span className="admin-code-row__code">{c.code}</span>
                <button
                  className="admin-code-row__copy"
                  onClick={() => copyCode(c.code)}
                  title="Copy to clipboard"
                >
                  {copied === c.code ? '✓ Copied' : 'Copy'}
                </button>
                <button
                  className="admin-code-row__delete"
                  onClick={() => deleteCode(c.id)}
                  title="Delete"
                >
                  ✕
                </button>
              </div>
            ))}
          </div>
        )}

        {usedCodes.length > 0 && (
          <div className="admin-codes admin-codes--used">
            <div className="admin-codes__header">Used ({usedCodes.length})</div>
            {usedCodes.map(c => (
              <div key={c.id} className="admin-code-row admin-code-row--used">
                <span className="admin-code-row__code">{c.code}</span>
                <span className="admin-code-row__used-by">
                  → {c.usedByUsername ?? 'unknown'}
                </span>
              </div>
            ))}
          </div>
        )}

        {codes.length === 0 && (
          <p className="admin-empty">No invite codes yet. Generate some above.</p>
        )}
      </section>

      {/* ── Players ──────────────────────────────────────────────────────── */}
      <section className="admin-section">
        <h3 className="admin-section__title">Players ({players.length})</h3>
        <table className="admin-table">
          <thead>
            <tr>
              <th>Username</th>
              <th>Display name</th>
              <th>Role</th>
              <th>Last login</th>
              <th></th>
            </tr>
          </thead>
          <tbody>
            {players.map(p => (
              <>
                <tr key={p.id}>
                  <td>{p.username}</td>
                  <td>{p.displayName}</td>
                  <td>
                    <span className={`admin-role ${p.role === 'ADMIN' ? 'admin-role--admin' : ''}`}>
                      {p.role}
                    </span>
                  </td>
                  <td className="admin-table__muted">
                    {p.lastLoginAt ? new Date(p.lastLoginAt).toLocaleString() : '—'}
                  </td>
                  <td>
                    {resetDone === p.id ? (
                      <span className="admin-reset-ok">Password reset</span>
                    ) : (
                      <button
                        className="admin-btn admin-btn--sm"
                        onClick={() => resetTarget === p.id ? cancelReset() : openReset(p.id)}
                      >
                        {resetTarget === p.id ? 'Cancel' : 'Reset PW'}
                      </button>
                    )}
                  </td>
                </tr>
                {resetTarget === p.id && (
                  <tr key={`${p.id}-reset`} className="admin-reset-row">
                    <td colSpan={5}>
                      <form className="admin-reset-form" onSubmit={e => void submitReset(e, p.id)}>
                        <input
                          className="admin-reset-input"
                          type="password"
                          placeholder="New password (min 6 chars)"
                          value={resetPw}
                          onChange={e => setResetPw(e.target.value)}
                          autoFocus
                          disabled={resetBusy}
                        />
                        <button
                          className="admin-btn admin-btn--sm"
                          type="submit"
                          disabled={resetBusy || resetPw.length < 6}
                        >
                          {resetBusy ? 'Saving…' : 'Set password'}
                        </button>
                        {resetError && <span className="admin-reset-error">{resetError}</span>}
                      </form>
                    </td>
                  </tr>
                )}
              </>
            ))}
          </tbody>
        </table>
      </section>
    </div>
  );
}
