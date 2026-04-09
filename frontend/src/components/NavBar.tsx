import { useState } from 'react';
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
  const [showChangePw, setShowChangePw] = useState(false);

  if (!player) return null;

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

      <div className="navbar__user">
        <span className="navbar__username">
          {player.displayName}
          {player.role === 'GUEST' && <span className="navbar__guest-tag"> (guest)</span>}
        </span>
        {player.role === 'ADMIN' && (
          <span className="navbar__role-badge">admin</span>
        )}
        {player.role !== 'GUEST' && (
          <button className="navbar__change-pw" onClick={() => setShowChangePw(true)}>
            Change password
          </button>
        )}
        <button className="navbar__logout" onClick={logout}>
          {player.role === 'GUEST' ? 'Leave' : 'Logout'}
        </button>
      </div>

      {showChangePw && <ChangePasswordModal onClose={() => setShowChangePw(false)} />}
    </nav>
  );
}
