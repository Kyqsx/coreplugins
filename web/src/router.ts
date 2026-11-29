import { useEffect, useRef, useState } from 'react';

export function useHash(): string {
  const [h, setH] = useState(() => window.location.hash || '#/');
  const currentHash = useRef(h);
  useEffect(() => {
    const f = () => {
      const next = window.location.hash || '#/';
      const previous = currentHash.current;
      currentHash.current = next;
      setH(next);
      const isOverlay = (hash: string) => /^#\/plugin\/|^#\/pedido\/\d+$/.test(hash);
      if (!isOverlay(previous) && !isOverlay(next)) window.scrollTo(0, 0);
    };
    window.addEventListener('hashchange', f);
    return () => window.removeEventListener('hashchange', f);
  }, []);
  return h;
}

export const go = (h: string) => { window.location.hash = h; };

export const safeDecode = (t: string) => { try { return decodeURIComponent(t); } catch { return t; } };

/** "/pedido/123" -> 123 (o pedido abre como modal por cima da página anterior); qualquer outra rota -> null. */
export const parseOrderRoute = (path: string): number | null => (/^\/pedido\/\d+$/.test(path) ? Number(path.slice(8)) : null);

/** "/plugin/coreeconomies" -> "coreeconomies" (detalhes abrem como modal). */
export const parsePluginRoute = (path: string): string | null => {
  const match = /^\/plugin\/(.+)$/.exec(path);
  if (!match) return null;
  try { return decodeURIComponent(match[1]); } catch { return match[1]; }
};
