import type { ReactNode } from 'react';
import type { Session } from './api';
import { AdminPage } from './Admin';
import { NeedLogin } from './components/NeedLogin';
import { HomePage } from './pages/HomePage';
import { PluginPage } from './pages/PluginPage';
import { ClientArea } from './pages/area/ClientArea';
import { safeDecode } from './router';

/** O que o App entrega para as páginas (carrinho, sessão e abertura dos modais). */
export interface RouteCtx {
  cart: string[];
  setCart: (c: string[]) => void;
  session: Session | null;
  openCart: () => void;
  openAuth: (m: 'login' | 'register') => void;
  /** muda quando um pedido é pago/fechado, para a Área do Cliente recarregar. */
  refreshKey: number;
}

interface Route {
  match: (path: string) => boolean;
  render: (path: string, ctx: RouteCtx) => ReactNode;
}

// A primeira rota que bater vence; a home é o padrão.
// (#/pedido/ID e #/carrinho não estão aqui: abrem modais por cima da página atual, ver App.tsx)
const ROUTES: Route[] = [
  {
    match: p => p.startsWith('/plugin/'),
    render: (p, c) => <PluginPage id={safeDecode(p.slice(8))} cart={c.cart} setCart={c.setCart} session={c.session} openCart={c.openCart} />,
  },
  {
    match: p => p === '/admin',
    render: () => <AdminPage />,
  },
  {
    match: p => p === '/area' || p.startsWith('/area/') || p === '/saldo',
    render: (p, c) => c.session
      ? <ClientArea path={p} refreshKey={c.refreshKey} name={c.session.name} />
      : <NeedLogin openAuth={c.openAuth} />,
  },
];

const HOME: Route = {
  match: () => true,
  render: (_p, c) => <HomePage cart={c.cart} setCart={c.setCart} session={c.session} openCart={c.openCart} openAuth={c.openAuth} />,
};

export function renderRoute(path: string, ctx: RouteCtx): ReactNode {
  return (ROUTES.find(r => r.match(path)) ?? HOME).render(path, ctx);
}
