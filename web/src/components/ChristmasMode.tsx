import { useEffect, useState } from 'react';
import { api } from '../api';
import type { SiteTheme } from '../api';
import { SnowCanvas } from './SnowCanvas';

/** Evento disparado pelo painel admin ao salvar, para o site refletir na hora (sem esperar o cache). */
export const THEME_EVENT = 'coreplugins-theme';

const NIGHT_COLOR = '#071433';

/** "Modo Natal": quando o admin ativa, o site ganha neve e (opcional) céu noturno. */
export function ChristmasMode() {
  const [theme, setTheme] = useState<SiteTheme | null>(null);

  useEffect(() => {
    let alive = true;
    const load = () => { api.theme().then(t => { if (alive) setTheme(t); }).catch(() => { /* sem tema: site normal */ }); };
    const onShow = () => { if (document.visibilityState === 'visible') load(); };
    const onSaved = (e: Event) => setTheme((e as CustomEvent<SiteTheme>).detail);
    load();
    document.addEventListener('visibilitychange', onShow);
    window.addEventListener(THEME_EVENT, onSaved);
    return () => { alive = false; document.removeEventListener('visibilitychange', onShow); window.removeEventListener(THEME_EVENT, onSaved); };
  }, []);

  const on = !!theme?.christmas;
  const night = on && !!theme?.nightSky;
  useEffect(() => {
    const root = document.documentElement;
    root.classList.toggle('xmas', on);
    root.classList.toggle('xmas-night', night);
    const meta = document.querySelector<HTMLMetaElement>('meta[name="theme-color"]');
    const prev = meta?.content;
    if (meta && night) meta.content = NIGHT_COLOR;
    return () => { root.classList.remove('xmas', 'xmas-night'); if (meta && prev) meta.content = prev; };
  }, [on, night]);

  return on ? <SnowCanvas intensity={theme?.snowIntensity ?? 2} /> : null;
}
