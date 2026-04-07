// ── Domain types ──────────────────────────────────────────────────────────────

export interface Card {
  rank: string; // "TWO" | "THREE" | ... | "ACE"
  suit: string; // "CLUBS" | "DIAMONDS" | "HEARTS" | "SPADES"
}

export interface PlayerView {
  id: string;
  name: string;
  chips: number;
  folded: boolean;
  allIn: boolean;
  cardCount: number;
  holeCards: Card[]; // non-empty only at showdown (or for self)
  currentBet: number;
  seatNumber: number;
}

export type GameStage = 'PRE_FLOP' | 'FLOP' | 'TURN' | 'RIVER' | 'SHOWDOWN';
export type ActionType = 'FOLD' | 'CHECK' | 'CALL' | 'RAISE' | 'ALL_IN';

export interface GameState {
  playerId: string;
  myHoleCards: Card[];
  players: PlayerView[];
  communityCards: Card[];
  pot: number;
  stage: GameStage;
  currentPlayerId: string | null;
  validActions: ActionType[];
  handNumber: number;
  dealerSeatIndex: number;
  streetBet: number;
  minRaiseTo: number;
  lastActions: Record<string, string>;
  actionDeadlineMs: number; // epoch ms when current turn expires; 0 = no timer
}

export interface ScoreEntry {
  playerId: string;
  name: string;
  chips: number;
  totalBuyins: number;
  connected: boolean;
  canRebuy: boolean;
}

// ── Wire protocol ─────────────────────────────────────────────────────────────

export type InboundMessage =
  | { type: 'ACTION'; action: 'FOLD' | 'CHECK' | 'CALL' | 'ALL_IN' }
  | { type: 'ACTION'; action: 'RAISE'; amount: number }
  | { type: 'START_HAND' }
  | { type: 'REBUY' }
  | { type: 'ASSIGN_HOST'; targetPlayerId: string };

export type OutboundMessage =
  | { type: 'GAME_STATE'; state: GameState }
  | { type: 'ERROR'; message: string }
  | { type: 'HAND_RESULT'; winners: string[]; hands: Record<string, string>; pot: number }
  | { type: 'PLAYER_JOINED'; playerName: string; seatNumber: number }
  | { type: 'PLAYER_LEFT'; playerName: string }
  | { type: 'SCOREBOARD'; roomName: string; hostPlayerId: string; entries: ScoreEntry[] };

// ── Lobby types ───────────────────────────────────────────────────────────────

export interface RoomSummary {
  roomId: string;
  roomName: string;
  connectedPlayerCount: number;
  maxPlayers: number;
  variant: string;
  blinds: string;
  startingChips: number;
  status: 'EMPTY' | 'WAITING' | 'PLAYING';
  connectedPlayers: string[];
}

export interface GameConfig {
  startingChips: number;
  smallBlind: number;
  bigBlind: number;
  actionTimeoutSeconds: number;
}

// ── Auth types ────────────────────────────────────────────────────────────────

export interface PlayerInfo {
  id: string;
  username: string;
  displayName: string;
  role: 'PLAYER' | 'ADMIN';
}
