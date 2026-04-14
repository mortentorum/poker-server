import { useState, useCallback } from 'react';

export interface Settings {
  fourColorDeck: boolean;
  showCurrentHand: boolean;
  cardScale: number;
  mobileLayout: 'auto' | 'desktop' | 'mobile';
}

const STORAGE_KEY = 'poker_settings';

function loadSettings(): Settings {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<Settings>;
      return {
        fourColorDeck:   parsed.fourColorDeck   ?? false,
        showCurrentHand: parsed.showCurrentHand ?? true,
        cardScale:       parsed.cardScale        ?? 1.0,
        mobileLayout:    parsed.mobileLayout     ?? 'auto',
      };
    }
  } catch {
    // ignore
  }
  return { fourColorDeck: false, showCurrentHand: true, cardScale: 1.0, mobileLayout: 'auto' };
}

function saveSettings(s: Settings): void {
  try { localStorage.setItem(STORAGE_KEY, JSON.stringify(s)); } catch { /* ignore */ }
}

export function useSettings() {
  const [settings, setSettings] = useState<Settings>(loadSettings);

  const update = useCallback((patch: Partial<Settings>) => {
    setSettings(prev => {
      const next = { ...prev, ...patch };
      saveSettings(next);
      return next;
    });
  }, []);

  return { settings, update };
}
