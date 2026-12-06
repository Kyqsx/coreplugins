import { useCallback, useEffect, useState } from 'react';
import { api } from '../../api';
import type { LibraryItem, Order, ServerView } from '../../api';
import { msg } from '../../lib/format';
import { WalletPage } from '../WalletPage';
import { AreaHome } from './AreaHome';
import { MyPluginsPage } from './MyPluginsPage';
import { BugsPage } from './BugsPage';
import { OrdersPage } from './OrdersPage';
import { ServersPage } from './ServersPage';

// ---------- Área do Cliente ----------
// ---------- Área do Cliente: mesmo visual da home e do carrinho ----------
export const AREA_NAV: { to: string; icon: string; label: string }[] = [
  { to: '/area', icon: 'fa-house', label: 'Início' },
  { to: '/area/plugins', icon: 'fa-puzzle-piece', label: 'Meus plugins' },
  { to: '/area/servidores', icon: 'fa-server', label: 'Servidores' },
  { to: '/area/pedidos', icon: 'fa-receipt', label: 'Pedidos' },
  { to: '/saldo', icon: 'fa-wallet', label: 'Saldo' },
  { to: '/area/bugs', icon: 'fa-bug', label: 'Reportar bug' },
];

/**
 * Moldura da Área do Cliente: faixa de céu (como a home), sidebar e a página escolhida. Fica montada ao trocar de
 * página (plugins, servidores e pedidos são carregados uma vez e recarregados a cada troca). {@code refreshKey}
 * muda quando um pedido é pago, para a biblioteca já aparecer atualizada.
 */
export function ClientArea({ path, refreshKey, name }: { path: string; refreshKey: number; name: string }) {
  const [library, setLibrary] = useState<LibraryItem[]>([]);
  const [servers, setServers] = useState<ServerView[]>([]);
  const [orders, setOrders] = useState<Order[]>([]);
  const [err, setErr] = useState('');
  const [ready, setReady] = useState(false);

  const reload = useCallback(async () => {
    try {
      const [l, s, o] = await Promise.all([api.library(), api.servers(), api.orders()]);
      setLibrary(l); setServers(s); setOrders(o); setErr('');
    } catch (e) { setErr(msg(e)); }
    setReady(true);
  }, []);
  useEffect(() => { reload(); }, [reload, path, refreshKey]);

  // a sidebar fica colada logo abaixo do header: guarda a altura real dele em --header-h
  useEffect(() => {
    const header = document.querySelector('header.top');
    if (!header) return;
    const set = () => document.documentElement.style.setProperty('--header-h', header.getBoundingClientRect().height + 'px');
    set();
    const ro = new ResizeObserver(set);
    ro.observe(header);
    return () => { ro.disconnect(); document.documentElement.style.removeProperty('--header-h'); };
  }, []);
  const replace = (s: ServerView) => setServers(prev => prev.map(x => (x.id === s.id ? s : x)));

  const active = (to: string) => (to === '/area' ? !AREA_NAV.some(n => n.to !== '/area' && n.to === path) : path === to);
  const isHome = active('/area');
  const counts: Record<string, number> = { '/area/plugins': library.length, '/area/servidores': servers.length };
  const first = name.trim().split(/\s+/)[0] || 'jogador';

  let page;
  if (path === '/saldo') page = <WalletPage />;
  else if (path === '/area/plugins') page = <MyPluginsPage library={library} servers={servers} ready={ready} />;
  else if (path === '/area/servidores') page = <ServersPage library={library} servers={servers} ready={ready} replace={replace} onAdded={s => setServers(prev => [...prev, s])} onDeleted={id => setServers(prev => prev.filter(x => x.id !== id))} />;
  else if (path === '/area/pedidos') page = <OrdersPage orders={orders} ready={ready} />;
  else if (path === '/area/bugs') page = <BugsPage library={library} />;
  else page = <AreaHome library={library} servers={servers} ready={ready} onAssigned={replace} />;

  return (
    <div className="area">
      <aside className="area-side">
        <div className="side-head">
          <span className="cart-headico"><i className="fa-solid fa-gauge-high" aria-hidden="true" /></span>
          <div><span className="kicker-sm">Painel</span><b>Minha conta</b></div>
        </div>
        <nav aria-label="Área do Cliente">
          {AREA_NAV.map(n => (
            <a key={n.to} href={'#' + n.to} className={active(n.to) ? 'on' : undefined} aria-current={active(n.to) ? 'page' : undefined}>
              <i className={'fa-solid ' + n.icon} aria-hidden="true" /> {n.label}
              {counts[n.to] !== undefined && counts[n.to] > 0 && <span className="nav-count">{counts[n.to]}</span>}
            </a>
          ))}
        </nav>
        <a className="btn primary block" href="#/"><i className="fa-solid fa-cart-plus" aria-hidden="true" /> Comprar plugins</a>
      </aside>

      <div className="area-main stack">
        {isHome && (
          <section className="sky sky-area" aria-label="Painel do cliente">
            <div className="sky-art" aria-hidden="true">
              <img className="cloud c1" src="/art/cloud.svg" alt="" />
              <img className="cloud c3" src="/art/cloud2.svg" alt="" />
              <img className="isle area-isle" src="/art/island-small.svg" alt="" />
            </div>
            <div className="sky-copy">
              <span className="kicker area-kicker">Área do Cliente</span>
              <h1>Olá, <span>{first}</span></h1>
              <div className="hero-stats">
                <span><i className="fa-solid fa-puzzle-piece" aria-hidden="true" /> {library.length} {library.length === 1 ? 'plugin' : 'plugins'}</span>
                <span><i className="fa-solid fa-server" aria-hidden="true" /> {servers.length} {servers.length === 1 ? 'servidor' : 'servidores'}</span>
              </div>
            </div>
          </section>
        )}
        {err && <p className="notice bad" role="alert">{err}</p>}
        {page}
      </div>
    </div>
  );
}
