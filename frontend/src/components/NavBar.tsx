import { useState, useRef, useEffect } from 'react';
import { useAuth } from '../contexts/AuthContext';
import ChangePasswordModal from './ChangePasswordModal';
import './NavBar.css';

type ActivePage = 'lobby' | 'scoreboard' | 'admin';

interface Props {
  activePage: ActivePage;
  onNavigate: (page: ActivePage) => void;
}

export default function NavBar({ activePage, onNavigate }: Props) {
  const { player, logout } = useAuth();
  const [menuOpen,    setMenuOpen]    = useState(false);
  const [showChangePw, setShowChangePw] = useState(false);
  const menuRef = useRef<HTMLDivElement>(null);

  // Close dropdown when clicking outside
  useEffect(() => {
    function handleClick(e: MouseEvent) {
      if (menuRef.current && !menuRef.current.contains(e.target as Node)) {
        setMenuOpen(false);
      }
    }
    document.addEventListener('mousedown', handleClick);
    return () => document.removeEventListener('mousedown', handleClick);
  }, []);

  if (!player) return null;

  function openChangePw() {
    setMenuOpen(false);
    setShowChangePw(true);
  }

  return (
    <nav className="navbar">
      <div className="navbar__brand">♠ Poker</div>

      <div className="navbar__links">
        <button
          className={`navbar__link ${activePage === 'lobby' ? 'navbar__link--active' : ''}`}
          onClick={() => onNavigate('lobby')}
        >
          Lobby
        </button>
        <button
          className={`navbar__link ${activePage === 'scoreboard' ? 'navbar__link--active' : ''}`}
          onClick={() => onNavigate('scoreboard')}
        >
          Scoreboard
        </button>
        {player.role === 'ADMIN' && (
          <button
            className={`navbar__link ${activePage === 'admin' ? 'navbar__link--active' : ''}`}
            onClick={() => onNavigate('admin')}
          >
            Admin
          </button>
        )}
      </div>

      {/* ── User menu ──────────────────────────────────────────────────────── */}
      <div className="navbar__user" ref={menuRef}>
        <button
          className={`navbar__user-btn ${menuOpen ? 'navbar__user-btn--open' : ''}`}
          onClick={() => setMenuOpen(v => !v)}
        >
          <span className="navbar__username">
            {player.displayName}
            {player.role === 'GUEST' && <span className="navbar__guest-tag"> (guest)</span>}
          </span>
          {player.role === 'ADMIN' && (
            <span className="navbar__role-badge">admin</span>
          )}
          <span className="navbar__chevron">{menuOpen ? '▴' : '▾'}</span>
        </button>

        {menuOpen && (
          <div className="navbar__dropdown">
            {player.role !== 'GUEST' && (
              <button className="navbar__dropdown-item" onClick={openChangePw}>
                Change password
              </button>
            )}
            <button className="navbar__dropdown-item navbar__dropdown-item--danger" onClick={logout}>
              {player.role === 'GUEST' ? 'Leave' : 'Logout'}
            </button>
          </div>
        )}
      </div>

      {showChangePw && <ChangePasswordModal onClose={() => setShowChangePw(false)} />}
    </nav>
  );
}
