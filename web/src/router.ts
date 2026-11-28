import { useEffect, useState } from 'react';

export function useHash(): string {
  const [h, setH] = useState(() => window.location.hash || '#/');
  useEffect(() => {
    const f = () => { setH(window.location.hash || '#/'); window.scrollTo(0, 0); };
    window.addEventListener('hashchange', f);
    return () => window.removeEventListener('hashchange', f);
  }, []);
  return h;
}

export const go = (h: string) => { window.location.hash = h; };

export const safeDecode = (t: string) => { try { return decodeURIComponent(t); } catch { return t; } };

/** "/pedido/123" -> 123 (o pedido abre como modal por cima da página anterior); qualquer outra rota -> null. */
export const parseOrderRoute = (path: string): number | null => (/^\/pedido\/\d+$/.test(path) ? Number(path.slice(8)) : null);
