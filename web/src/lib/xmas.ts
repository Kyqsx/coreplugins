import { useSyncExternalStore } from 'react';

const root = document.documentElement;

/** true enquanto o Modo Natal está ligado (classe "xmas" no <html>). */
export function useXmas(): boolean {
  return useSyncExternalStore(
    cb => {
      const o = new MutationObserver(cb);
      o.observe(root, { attributes: true, attributeFilter: ['class'] });
      return () => o.disconnect();
    },
    () => root.classList.contains('xmas'),
  );
}

/** Caminho da arte: no Natal usa a versão "-christmas" (ex.: island-big-christmas.svg). */
export const art = (name: string, xmas: boolean) => `/art/${name}${xmas ? '-christmas' : ''}.svg`;