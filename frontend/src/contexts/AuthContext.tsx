import { createContext, useContext, useState, useEffect, type ReactNode } from 'react';
import type { PlayerInfo } from '../types/game';

interface AuthContextValue {
  player: PlayerInfo | null;
  loading: boolean;
  login: (username: string, password: string) => Promise<void>;
  guestLogin: (displayName: string) => Promise<void>;
  logout: () => Promise<void>;
  /** Called by RegisterPage after a successful registration response. */
  setPlayer: (p: PlayerInfo) => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [player, setPlayer] = useState<PlayerInfo | null>(null);
  const [loading, setLoading] = useState(true);

  // On mount, check whether a session cookie is already valid
  useEffect(() => {
    fetch('/api/auth/me', { credentials: 'include' })
      .then(res => (res.ok ? res.json() : null))
      .then((data: PlayerInfo | null) => setPlayer(data))
      .catch(() => setPlayer(null))
      .finally(() => setLoading(false));
  }, []);

  async function login(username: string, password: string) {
    const res = await fetch('/api/auth/login', {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password }),
    });
    if (!res.ok) {
      const body = await res.json().catch(() => ({})) as { error?: string };
      throw new Error(body.error ?? 'Login failed');
    }
    const info = await res.json() as PlayerInfo;
    setPlayer(info);
  }

  async function guestLogin(displayName: string) {
    const res = await fetch('/api/auth/guest', {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ displayName }),
    });
    if (!res.ok) {
      const body = await res.json().catch(() => ({})) as { error?: string };
      throw new Error(body.error ?? 'Guest login failed');
    }
    const info = await res.json() as PlayerInfo;
    setPlayer(info);
  }

  async function logout() {
    await fetch('/api/auth/logout', { method: 'POST', credentials: 'include' });
    setPlayer(null);
  }

  return (
    <AuthContext.Provider value={{ player, loading, login, guestLogin, logout, setPlayer }}>
      {children}
    </AuthContext.Provider>
  );
}

/** Convenience hook — throws if used outside <AuthProvider>. */
export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside <AuthProvider>');
  return ctx;
}
