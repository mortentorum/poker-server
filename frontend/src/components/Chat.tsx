import { useEffect, useRef, useState } from 'react';
import type { ChatMessage } from '../types/game';
import './Chat.css';

interface Props {
  messages: ChatMessage[];
  myName: string;
  onSend: (text: string) => void;
}

function formatTime(ms: number): string {
  const d = new Date(ms);
  return d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
}

export default function Chat({ messages, myName, onSend }: Props) {
  const [draft, setDraft] = useState('');
  const listRef = useRef<HTMLDivElement>(null);

  // Auto-scroll to bottom when new messages arrive
  useEffect(() => {
    if (listRef.current) {
      listRef.current.scrollTop = listRef.current.scrollHeight;
    }
  }, [messages.length]);

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    const trimmed = draft.trim();
    if (!trimmed) return;
    onSend(trimmed);
    setDraft('');
  }

  return (
    <div className="chat">
      <div className="chat__messages" ref={listRef}>
        {messages.length === 0 ? (
          <div className="chat__empty">No messages yet</div>
        ) : (
          messages.map((msg, i) => (
            <div
              key={i}
              className={`chat__message ${msg.playerName === myName ? 'chat__message--me' : ''}`}
            >
              <span className="chat__sender">{msg.playerName === myName ? 'You' : msg.playerName}</span>
              <span className="chat__text">{msg.text}</span>
              <span className="chat__time">{formatTime(msg.timestamp)}</span>
            </div>
          ))
        )}
      </div>
      <form className="chat__form" onSubmit={handleSubmit}>
        <input
          className="chat__input"
          type="text"
          placeholder="Type a message…"
          value={draft}
          onChange={e => setDraft(e.target.value)}
          maxLength={300}
          autoComplete="off"
        />
        <button className="chat__send" type="submit" disabled={!draft.trim()}>
          ↵
        </button>
      </form>
    </div>
  );
}
