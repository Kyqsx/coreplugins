// ---------- carrinho (localStorage, só ids; o preço vem sempre do servidor) ----------
export const CART_KEY = 'coreplugins.cart';

export function loadCart(): string[] {
  try { const v = JSON.parse(localStorage.getItem(CART_KEY) ?? '[]'); return Array.isArray(v) ? v.filter(x => typeof x === 'string') : []; } catch { return []; }
}

export function saveCart(c: string[]) { try { localStorage.setItem(CART_KEY, JSON.stringify(c)); } catch { /* sem storage */ } }
