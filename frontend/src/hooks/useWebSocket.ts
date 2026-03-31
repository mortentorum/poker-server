import { useCallback, useEffect, useRef, useState } from 'react';
import type { ActionType, GameState, InboundMessage, OutboundMessage, ScoreEntry } from '../types/game';

const RECONNECT_DELAY_MS = 3000;

interface UseWebSocketResult {
  gameState: GameState | null;
  connectedPlayers: string[];
  scoreboard: ScoreEntry[];
  roomName: string;
  connected: boolean;
  error: string | null;
  lastHandResult: { winners: string[]; hands: Record<string, string>; pot: number } | null;
  sendAction: (action: ActionType, amount?: number) => void;
  startHand: () => void;
  sendRebuy: () => void;
}

export function useWebSocket(roomId: string, playerName: string): UseWebSocketResult {
  const [gameState, setGameState] = useState<GameState | null>(null);
  const [connectedPlayers, setConnectedPlayers] = useState<string[]>([]);
  const [scoreboard, setScoreboard] = useState<ScoreEntry[]>([]);
  const [roomName, setRoomName] = useState<string>(roomId);
  const [connected, setConnected] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [lastHandResult, setLastHandResult] = useState<{
    winners: string[];
    hands: Record<string, string>;
    pot: number;
  } | null>(null);

  const wsRef = useRef<WebSocket | null>(null);
  const reconnectTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const unmounted = useRef(false);

  const connect = useCallback(() => {
    if (unmounted.current) return;

    const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws';
    const host = window.location.host;
    const url = `${protocol}://${host}/ws/game/${roomId}/${encodeURIComponent(playerName)}`;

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
          // Clear the previous hand result when a new hand begins
          if (msg.state.stage !== 'SHOWDOWN' && msg.state.handNumber > 0) {
            setLastHandResult(null);
          }
          break;
        case 'ERROR':
          setError(msg.message);
          // Clear after 4 s so it doesn't stick forever
          setTimeout(() => setError(null), 4000);
          break;
        case 'HAND_RESULT':
          setLastHandResult({ winners: msg.winners, hands: msg.hands, pot: msg.pot });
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
          break;
      }
    };

    ws.onclose = () => {
      // Ignore close events from a superseded connection (e.g. StrictMode remount
      // closes the first WS after the second one has already taken over).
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
  }, [roomId, playerName]);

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

  const startHand = useCallback(() => {
    send({ type: 'START_HAND' });
  }, [send]);

  const sendRebuy = useCallback(() => {
    send({ type: 'REBUY' });
  }, [send]);

  return {
    gameState, connectedPlayers, scoreboard, roomName,
    connected, error, lastHandResult,
    sendAction, startHand, sendRebuy,
  };
}
