// ---------- visual: categoria colorida + ícone pixelado original ----------
export const norm = (t: string) => t.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();

/** diamond: otimização/core/segurança · redstone: PvP/combate · amethyst: rankup/economia/caixas · gold: minigames/vip */
export function catColor(cat: string | null): string {
  const c = norm(cat ?? '');
  if (/(otimiz|core|segur|perform|admin|anti)/.test(c)) return 'diamond';
  if (/(pvp|faction|combate|guerra|clan)/.test(c)) return 'redstone';
  if (/(rank|econom|caixa|loja|shop|mina|maquina|spawner|armaz)/.test(c)) return 'amethyst';
  if (/(minigame|diversao|vip|evento|jogo)/.test(c)) return 'gold';
  return '';
}

export const CAT_HEX: Record<string, string> = { diamond: '#38BDF8', redstone: '#EF4444', amethyst: '#A855F7', gold: '#F59E0B', '': '#10B981' };
