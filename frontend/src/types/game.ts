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
  maxRaiseTo: number; // 0 means no limit / same as all-in
  lastActions: Record<string, string>;
  actionDeadlineMs: number; // epoch ms when current turn expires; 0 = no timer
  myCurrentHighHand?: string; // e.g. "TWO_PAIR"; null/absent when not yet evaluatable
  myCurrentLowHand?: string;  // Hi-Lo games only; null/absent when no qualifying low
  potLimit?: boolean;         // true when the variant uses pot-limit betting
  starBoard?: (Card | null)[][] | null; // 3×3 grid for Star variant; null for other variants
  variantKey?: string;        // e.g. "TEXAS_HOLDEM", "STAR" — changes each hand in DC mode
  variantName?: string;       // human-readable name for display
}

export interface ScoreEntry {
  playerId: string;
  name: string;
  chips: number;
  totalBuyins: number;
  connected: boolean;
  canRebuy: boolean;
}

// ── Dealer's-choice types ─────────────────────────────────────────────────────

export interface DealerChoiceVariantOption {
  key: string;
  name: string;
}

export interface DealerChoiceRequest {
  dealerPlayerId: string;
  dealerName: string;
  variants: DealerChoiceVariantOption[];
  deadlineMs: number;
}

// ── Wire protocol ─────────────────────────────────────────────────────────────

export type InboundMessage =
  | { type: 'ACTION'; action: 'FOLD' | 'CHECK' | 'CALL' | 'ALL_IN' }
  | { type: 'ACTION'; action: 'RAISE'; amount: number }
  | { type: 'START_HAND' }
  | { type: 'REBUY' }
  | { type: 'ASSIGN_HOST'; targetPlayerId: string }
  | { type: 'CHAT'; text: string }
  | { type: 'SELECT_VARIANT'; variantKey: string };

export interface WinnerInfo {
  playerName: string;
  hand: string;
  chips: number;
}

export interface HandResultMessage {
  winners: string[];
  hands: Record<string, string>;
  pot: number;
  highWinners: WinnerInfo[];
  lowWinners: WinnerInfo[];
  noLowQualified: boolean;
  handCards?: Record<string, Card[]>; // best-five cards per player name
}

export interface ChatMessage {
  playerName: string;
  text: string;
  timestamp: number; // epoch ms
}

export interface ActionEvent {
  handNumber: number;
  stage: GameStage;
  playerId: string;
  playerName: string;
  action: ActionType;
  amount: number;          // total bet level for RAISE, 0 otherwise
  potAfter: number;
  streetBetAfter: number;
  timestamp: number;       // epoch ms
}

export type WinHalf = 'POT' | 'HIGH' | 'LOW' | 'FOLD';

export interface WinEntry {
  playerId: string;
  playerName: string;
  amount: number;
  handDescription: string; // "FULL_HOUSE", "A-2-3-4-7", or "" for fold wins
  half: WinHalf;
}

export interface HandWinEvent {
  handNumber: number;
  winners: WinEntry[];
  timestamp: number;
}

/**
 * Unified action-log item so the log can render player actions and
 * per-hand win outcomes in insertion order.
 */
export type ActionLogItem =
  | { kind: 'action'; event: ActionEvent }
  | { kind: 'win';    event: HandWinEvent };

export type OutboundMessage =
  | { type: 'GAME_STATE'; state: GameState }
  | { type: 'ERROR'; message: string }
  | ({ type: 'HAND_RESULT' } & HandResultMessage)
  | { type: 'PLAYER_JOINED'; playerName: string; seatNumber: number }
  | { type: 'PLAYER_LEFT'; playerName: string }
  | { type: 'SCOREBOARD'; roomName: string; hostPlayerId: string; nextDealerPlayerId: string | null; entries: ScoreEntry[] }
  | ({ type: 'CHAT_MESSAGE' } & ChatMessage)
  | ({ type: 'DEALER_CHOICE_REQUEST' } & DealerChoiceRequest)
  | ({ type: 'ACTION_EVENT' } & ActionEvent)
  | ({ type: 'HAND_WIN_EVENT' } & HandWinEvent);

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
  role: 'PLAYER' | 'ADMIN' | 'GUEST';
}

// ── Variant metadata ──────────────────────────────────────────────────────────

export interface VariantInfo {
  key: string;
  label: string;
  bettingStructure: 'No-limit' | 'Pot-limit';
}

export const VARIANTS: VariantInfo[] = [
  { key: 'TEXAS_HOLDEM',   label: "Texas Hold'em",   bettingStructure: 'No-limit'  },
  { key: 'OMAHA',          label: 'Omaha',            bettingStructure: 'Pot-limit' },
  { key: 'OMAHA_5',        label: 'Omaha 5',          bettingStructure: 'Pot-limit' },
  { key: 'OMAHA_6',        label: 'Omaha 6',          bettingStructure: 'Pot-limit' },
  { key: 'OMAHA_HILO',     label: 'Omaha Hi-Lo',      bettingStructure: 'Pot-limit' },
  { key: 'OMAHA_5_HILO',   label: 'Omaha 5 Hi-Lo',    bettingStructure: 'Pot-limit' },
  { key: 'OMAHA_6_HILO',   label: 'Omaha 6 Hi-Lo',    bettingStructure: 'Pot-limit' },
  { key: 'STAR',           label: 'Star',              bettingStructure: 'Pot-limit' },
  { key: 'DEALERS_CHOICE', label: "Dealer's Choice",   bettingStructure: 'No-limit'  },
];
