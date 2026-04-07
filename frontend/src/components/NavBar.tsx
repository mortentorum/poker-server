import { useAuth } from '../contexts/AuthContext';
import './NavBar.css';

type ActivePage = 'lobby' | 'scoreboard' | 'admin';

interface Props {
  activePage: ActivePage;
  onNavigate: (page: ActivePage) => void;
}

export default function NavBar({ activePage, onNavigate }: Props) {
  const { player, logout } = useAuth();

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
        <span className="navbar__username">{player.displayName}</span>
        {player.role === 'ADMIN' && (
          <span className="navbar__role-badge">admin</span>
        )}
        <button className="navbar__logout" onClick={logout}>
          Logout
        </button>
      </div>
    </nav>
  );
}
