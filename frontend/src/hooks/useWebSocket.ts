import { useCallback, useEffect, useRef, useState } from 'react';
import type { ActionLogItem, ActionType, ChatMessage, DealerChoiceRequest, GameState, HandResultMessage, InboundMessage, OutboundMessage, ScoreEntry } from '../types/game';

const RECONNECT_DELAY_MS = 3000;

interface UseWebSocketResult {
  gameState: GameState | null;
  connectedPlayers: string[];
  scoreboard: ScoreEntry[];
  roomName: string;
  hostPlayerId: string | null;
  nextDealerPlayerId: string | null;
  dealerChoiceRequest: DealerChoiceRequest | null;
  connected: boolean;
  error: string | null;
  lastHandResult: HandResultMessage | null;
  chatMessages: ChatMessage[];
  actionLog: ActionLogItem[];
  sendAction: (action: ActionType, amount?: number) => void;
  startHand: () => void;
  sendRebuy: () => void;
  assignHost: (targetPlayerId: string) => void;
  sendChat: (text: string) => void;
  selectVariant: (variantKey: string) => void;
}

/**
 * Manages the WebSocket connection to a game room.
 *
 * Player identity is resolved server-side from the session cookie — the
 * caller no longer needs to supply a player name.
 */
export function useWebSocket(roomId: string): UseWebSocketResult {
  const [gameState, setGameState] = useState<GameState | null>(null);
  const [connectedPlayers, setConnectedPlayers] = useState<string[]>([]);
  const [scoreboard, setScoreboard] = useState<ScoreEntry[]>([]);
  const [roomName, setRoomName] = useState<string>(roomId);
  const [hostPlayerId, setHostPlayerId] = useState<string | null>(null);
  const [nextDealerPlayerId, setNextDealerPlayerId] = useState<string | null>(null);
  const [dealerChoiceRequest, setDealerChoiceRequest] = useState<DealerChoiceRequest | null>(null);
  const [connected, setConnected] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [lastHandResult, setLastHandResult] = useState<HandResultMessage | null>(null);
  const [chatMessages, setChatMessages] = useState<ChatMessage[]>([]);
  const [actionLog, setActionLog] = useState<ActionLogItem[]>([]);

  const wsRef = useRef<WebSocket | null>(null);
  const reconnectTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const unmounted = useRef(false);

  const connect = useCallback(() => {
    if (unmounted.current) return;

    const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws';
    const host = window.location.host;
    // No playerName in the URL — identity comes from the session cookie
    const url = `${protocol}://${host}/ws/game/${roomId}`;

    const ws = new WebSocket(url);
    wsRef.current = ws;

    ws.onopen = () => {
      setConnected(true);
      setError(null);
    };

    ws.onmessage = (event: MessageEvent) => {
      let msg: OutboundMessage;
      try {
        msg = JSON.parse(event.data as string) as OutboundMessage;
      } catch {
        console.warn('Received unparseable message:', event.data);
        return;
      }

      switch (msg.type) {
        case 'GAME_STATE':
          setGameState(msg.state);
          if (msg.state.stage !== 'SHOWDOWN' && msg.state.handNumber > 0) {
            setLastHandResult(null);
          }
          // Clear the DC request once a hand is in progress
          if (msg.state.stage !== 'SHOWDOWN' && msg.state.handNumber > 0) {
            setDealerChoiceRequest(null);
          }
          break;
        case 'ERROR':
          setError(msg.message);
          setTimeout(() => setError(null), 4000);
          break;
        case 'HAND_RESULT':
          setLastHandResult({
            winners: msg.winners,
            hands: msg.hands,
            pot: msg.pot,
            highWinners: msg.highWinners ?? [],
            lowWinners: msg.lowWinners ?? [],
            noLowQualified: msg.noLowQualified ?? false,
            handCards: msg.handCards,
          });
          break;
        case 'PLAYER_JOINED':
          setConnectedPlayers(prev =>
            prev.includes(msg.playerName) ? prev : [...prev, msg.playerName],
          );
          break;
        case 'PLAYER_LEFT':
          setConnectedPlayers(prev => prev.filter(n => n !== msg.playerName));
          break;
        case 'SCOREBOARD':
          setScoreboard(msg.entries);
          setRoomName(msg.roomName);
          setHostPlayerId(msg.hostPlayerId);
          setNextDealerPlayerId(msg.nextDealerPlayerId ?? null);
          break;
        case 'CHAT_MESSAGE':
          setChatMessages(prev => [...prev, { playerName: msg.playerName, text: msg.text, timestamp: msg.timestamp }]);
          break;
        case 'DEALER_CHOICE_REQUEST':
          setDealerChoiceRequest({
            dealerPlayerId: msg.dealerPlayerId,
            dealerName: msg.dealerName,
            variants: msg.variants,
            deadlineMs: msg.deadlineMs,
          });
          break;
        case 'ACTION_EVENT':
          setActionLog(prev => [...prev, { kind: 'action', event: {
            handNumber: msg.handNumber,
            stage: msg.stage,
            playerId: msg.playerId,
            playerName: msg.playerName,
            action: msg.action,
            amount: msg.amount,
            potAfter: msg.potAfter,
            streetBetAfter: msg.streetBetAfter,
            timestamp: msg.timestamp,
          }}]);
          break;
        case 'HAND_WIN_EVENT':
          setActionLog(prev => [...prev, { kind: 'win', event: {
            handNumber: msg.handNumber,
            winners: msg.winners,
            timestamp: msg.timestamp,
          }}]);
          break;
      }
    };

    ws.onclose = () => {
      if (wsRef.current !== ws) return;
      setConnected(false);
      wsRef.current = null;
      if (!unmounted.current) {
        reconnectTimer.current = setTimeout(connect, RECONNECT_DELAY_MS);
      }
    };

    ws.onerror = () => {
      if (wsRef.current !== ws) return;
      setError('Connection error — retrying…');
      ws.close();
    };
  }, [roomId]);

  useEffect(() => {
    unmounted.current = false;
    connect();
    return () => {
      unmounted.current = true;
      if (reconnectTimer.current) clearTimeout(reconnectTimer.current);
      wsRef.current?.close();
    };
  }, [connect]);

  const send = useCallback((msg: InboundMessage) => {
    if (wsRef.current?.readyState === WebSocket.OPEN) {
      wsRef.current.send(JSON.stringify(msg));
    }
  }, []);

  const sendAction = useCallback(
    (action: ActionType, amount?: number) => {
      if (action === 'RAISE' && amount !== undefined) {
        send({ type: 'ACTION', action: 'RAISE', amount });
      } else if (action !== 'RAISE') {
        send({ type: 'ACTION', action });
      }
    },
    [send],
  );

  const startHand  = useCallback(() => send({ type: 'START_HAND' }), [send]);
  const sendRebuy  = useCallback(() => send({ type: 'REBUY' }), [send]);
  const assignHost = useCallback(
    (targetPlayerId: string) => send({ type: 'ASSIGN_HOST', targetPlayerId }),
    [send],
  );
  const sendChat = useCallback(
    (text: string) => send({ type: 'CHAT', text }),
    [send],
  );
  const selectVariant = useCallback(
    (variantKey: string) => send({ type: 'SELECT_VARIANT', variantKey }),
    [send],
  );

  return {
    gameState, connectedPlayers, scoreboard, roomName, hostPlayerId,
    nextDealerPlayerId, dealerChoiceRequest,
    connected, error, lastHandResult, chatMessages, actionLog,
    sendAction, startHand, sendRebuy, assignHost, sendChat, selectVariant,
  };
}
