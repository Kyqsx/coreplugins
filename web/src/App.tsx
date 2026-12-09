import { useCallback, useEffect, useState, useRef } from 'react';
import { api, brl, getSession, setSession } from './api';
import type { CatalogItem, Order, Session } from './api';
import { AnnouncementBar } from './components/AnnouncementBar';
import { ChristmasMode } from './components/ChristmasMode';
import { Footer } from './components/Footer';
import { loadCart, saveCart } from './lib/cart';
import { categoriesOf, setCategories, setCategoryFilter, useCatalogFilter } from './lib/catalogFilter';
import { AuthModal } from './modals/AuthModal';
import { CartModal } from './modals/CartModal';
import { OrderLoginGate, OrderModal } from './modals/OrderModal';
import { PaidModal } from './modals/PaidModal';
import { PluginModal } from './modals/PluginModal';
import { renderRoute } from './routes';
import { go, parseOrderRoute, parsePluginRoute, useHash } from './router';

export function App() {
  const hash = useHash();
  const [session, setSess] = useState<Session | null>(getSession());
  const [cart, setCart] = useState<string[]>(loadCart());
  const [cartOpen, setCartOpen] = useState(false);
  const [authMode, setAuthMode] = useState<'login' | 'register' | null>(null);
  const [balance, setBalance] = useState<number | null>(null);
  const openCart = useCallback(() => setCartOpen(true), []);
  // pedido PIX do carrinho: fica no App para sobreviver ao fechar o modal e esvaziar o carrinho quando for aprovado
  const [cartOrder, setCartOrder] = useState<Order | null>(null);
  const [cartOrderItems, setCartOrderItems] = useState<CatalogItem[]>([]);
  const [paidOrder, setPaidOrder] = useState<Order | null>(null);
  // detalhes do pedido: modal por cima da página em que o cliente estava (#/pedido/ID continua funcionando como link)
  const lastHash = useRef('');
  const [orderTick, setOrderTick] = useState(0);
  const closeCart = useCallback(() => { setCartOpen(false); setCartOrder(o => (o && o.status !== 'PENDING' ? null : o)); }, []);
  const openAuth = useCallback((m: 'login' | 'register') => setAuthMode(m), []);
  const closeAuth = useCallback(() => setAuthMode(null), []);

  // menu do celular (3 barras)
  const [menuOpen, setMenuOpen] = useState(false);
  const closeMenu = useCallback(() => setMenuOpen(false), []);
  const { categories, filter: categoryFilter } = useCatalogFilter();
  // as categorias do menu valem em qualquer página, então carrega o catálogo uma vez aqui
  useEffect(() => { api.catalog().then(items => setCategories(categoriesOf(items))).catch(() => { /* o menu só fica sem categorias */ }); }, []);
  useEffect(() => { setMenuOpen(false); }, [hash]);
  useEffect(() => {
    if (!menuOpen) return;
    const onKey = (e: KeyboardEvent) => { if (e.key === 'Escape') setMenuOpen(false); };
    const mq = window.matchMedia('(min-width: 721px)');
    const onMq = () => { if (mq.matches) setMenuOpen(false); };
    document.addEventListener('keydown', onKey);
    mq.addEventListener('change', onMq);
    return () => { document.removeEventListener('keydown', onKey); mq.removeEventListener('change', onMq); };
  }, [menuOpen]);

  useEffect(() => {
    const f = () => setSess(null);
    window.addEventListener('coreplugins-logout', f);
    return () => window.removeEventListener('coreplugins-logout', f);
  }, []);

  // saldo do cabeçalho: atualiza ao entrar, a cada troca de página e ao abrir/fechar o carrinho
  const [balanceTick, setBalanceTick] = useState(0);
  useEffect(() => {
    const f = () => setBalanceTick(t => t + 1);
    window.addEventListener('coreplugins-balance', f); // ex.: check-in diário creditou saldo
    return () => window.removeEventListener('coreplugins-balance', f);
  }, []);
  useEffect(() => {
    if (!session) { setBalance(null); return; }
    let alive = true;
    api.me().then(m => { if (alive) setBalance(m.balanceCents); }).catch(() => { /* o 401 já derruba a sessão */ });
    return () => { alive = false; };
  }, [session, hash, cartOpen, balanceTick]);

  const updateCart = (c: string[]) => { setCart(c); saveCart(c); };

  // Enquanto pendente, pergunta de novo a cada 4 s (o servidor consulta o gateway; não depende de webhook).
  useEffect(() => {
    if (!cartOrder || cartOrder.status !== 'PENDING') return;
    const id = cartOrder.id;
    const t = setInterval(() => { api.order(id).then(o => setCartOrder(cur => (cur && cur.id === id ? o : cur))).catch(() => { /* tenta de novo no próximo ciclo */ }); }, 4000);
    return () => clearInterval(t);
  }, [cartOrder?.id, cartOrder?.status]);
  // pagamento aprovado: esvazia o carrinho (mesmo com o modal fechado), fecha o carrinho e abre o modal de confirmação
  useEffect(() => {
    if (cartOrder?.status === 'PAID' && cartOrder.kind === 'PURCHASE') {
      updateCart([]); setCartOpen(false); setPaidOrder(cartOrder); setCartOrder(null);
    }
    /* eslint-disable-next-line */
  }, [cartOrder?.status]);
  const login = (s: Session) => { setSession(s); setSess(s); };
  const logout = () => { setCartOrder(null); setPaidOrder(null); api.logout().catch(() => { /* sem rede: a sessão local é apagada mesmo assim */ }); setSession(null); setSess(null); go('#/'); };

  const path = hash.replace(/^#/, '');
  const accountFirstName = session?.name.trim().split(/\s+/)[0] || 'jogador';
  const orderId = parseOrderRoute(path);
  const pluginId = parsePluginRoute(path);
  const isOverlay = orderId !== null || pluginId !== null;
  if (!isOverlay) lastHash.current = hash;
  // a página de fundo é a anterior; se o link foi aberto direto, cai em Pedidos (logado) ou na home
  const bgPath = orderId !== null
    ? (lastHash.current ? lastHash.current.replace(/^#/, '') : session ? '/area/pedidos' : '/')
    : pluginId !== null
      ? (lastHash.current ? lastHash.current.replace(/^#/, '') : '/')
      : path;
  const closeOrder = useCallback(() => { setOrderTick(t => t + 1); go(lastHash.current || (session ? '#/area/pedidos' : '#/')); }, [session]);
  const closePlugin = useCallback(() => go(lastHash.current || '#/'), []);

  // link antigo #/carrinho: abre o modal e volta para a home
  useEffect(() => { if (path === '/carrinho') { setCartOpen(true); go('#/'); } }, [path]);
  // links antigos #/entrar e #/cadastro: abrem o modal e voltam para a home
  useEffect(() => { if (path === '/entrar' || path === '/cadastro') { setAuthMode(path === '/entrar' ? 'login' : 'register'); go('#/'); } }, [path]);

  const page = renderRoute(bgPath, { cart, setCart: updateCart, session, openCart, openAuth, onAuthed: login, refreshKey: (paidOrder ? paidOrder.id : 0) + orderTick * 1000000 });

  const on = (p: string) => (path === p ? 'on' : undefined);
  const pickCategory = (c: string) => {
    setCategoryFilter(c);
    closeMenu();
    if (path !== '/') go('#/');
    setTimeout(() => document.getElementById('catalogo')?.scrollIntoView({ behavior: 'smooth' }), 150);
  };
  return (
    <>
      <ChristmasMode />
      <header className="top">
        <div className="wrap">
          <a className="brand" href="#/"><img className="brand-ico" src="/art/portal.svg" alt="" />Core<span>Plugins</span></a>
          <nav className="menu desk-only" aria-label="Principal">
            <a href="#/" className={on('/')}>Plugins</a>
          </nav>
          <nav className="menu" aria-label="Conta e carrinho">
            <button type="button" className="cart-btn" onClick={openCart} aria-label={`Abrir carrinho${cart.length ? ` (${cart.length} ${cart.length === 1 ? 'item' : 'itens'})` : ''}`}>
              <i className="fa-solid fa-cart-shopping" aria-hidden="true" />{cart.length > 0 && <span className="badge">{cart.length}</span>}
            </button>
            {session ? (
              <>
                <a href="#/saldo" className={'balance-btn desk-only' + (on('/saldo') ? ' on' : '')}><i className="fa-solid fa-wallet" aria-hidden="true" />{balance !== null ? ' ' + brl(balance) : ''}</a>
              <details className="account-menu desk-only">
                <summary className="balance-btn account-trigger" title={session.name} aria-label={`Menu da conta de ${session.name}`}>
                  <i className="fa-solid fa-user" aria-hidden="true" />
                  <span className="account-name">{accountFirstName}</span>
                  <i className="fa-solid fa-chevron-down account-chevron" aria-hidden="true" />
                </summary>
                <div className="account-submenu">
                  <a href="#/area" className={path === '/area' || path.startsWith('/area/') ? 'on' : undefined} onClick={e => { e.currentTarget.closest('details')?.removeAttribute('open'); }}>
                    <i className="fa-solid fa-user" aria-hidden="true" /> Área do Cliente
                  </a>
                  <button type="button" onClick={logout}><i className="fa-solid fa-right-from-bracket" aria-hidden="true" /> Sair</button>
                </div>
              </details>
              </>
            ) : (
              <>
                <a href="#/entrar" className="login-btn desk-only" onClick={e => { e.preventDefault(); openAuth('login'); }}><i className="fa-solid fa-right-to-bracket" aria-hidden="true" /> Entrar</a>
              </>
            )}
            <button type="button" className="cart-btn menu-toggle" onClick={() => setMenuOpen(o => !o)} aria-expanded={menuOpen} aria-controls="mobile-menu" aria-label={menuOpen ? 'Fechar menu' : 'Abrir menu'}>
              <i className={'fa-solid ' + (menuOpen ? 'fa-xmark' : 'fa-bars')} aria-hidden="true" />
            </button>
          </nav>
        </div>
        <AnnouncementBar />
        {menuOpen && (
          <>
            <button type="button" className="mobile-backdrop" tabIndex={-1} aria-hidden="true" onClick={closeMenu} />
            <nav id="mobile-menu" className="mobile-menu" aria-label="Menu">
              {categories.length > 1 && (
                <div className="mm-section">
                  <span className="mm-label">Categorias</span>
                  <div className="mm-chips" role="group" aria-label="Filtrar por categoria">
                    <button type="button" className={'chip' + (categoryFilter === '' ? ' on' : '')} onClick={() => pickCategory('')}>Todos</button>
                    {categories.map(c => <button type="button" key={c} className={'chip' + (categoryFilter === c ? ' on' : '')} onClick={() => pickCategory(c)}>{c}</button>)}
                  </div>
                </div>
              )}
              <div className="mm-actions">
                {session ? (
                  <>
                    <a className="btn primary block" href="#/area" onClick={closeMenu}><i className="fa-solid fa-user" aria-hidden="true" /> Área do Cliente</a>
                    <button type="button" className="btn block" onClick={() => { closeMenu(); logout(); }}><i className="fa-solid fa-right-from-bracket" aria-hidden="true" /> Sair</button>
                  </>
                ) : (
                  <a className="btn primary block" href="#/entrar" onClick={e => { e.preventDefault(); closeMenu(); openAuth('login'); }}><i className="fa-solid fa-right-to-bracket" aria-hidden="true" /> Entrar</a>
                )}
              </div>
            </nav>
          </>
        )}
      </header>
      <main className="wrap">{page}</main>
      <Footer />
      {cartOpen && <CartModal cart={cart} setCart={updateCart} session={session} onClose={closeCart} openAuth={openAuth} order={cartOrder} setOrder={setCartOrder} orderItems={cartOrderItems} setOrderItems={setCartOrderItems} />}
      {orderId !== null && session && <OrderModal id={orderId} onClose={closeOrder} clearCart={() => updateCart([])} openCart={openCart} />}
      {orderId !== null && !session && <OrderLoginGate openAuth={openAuth} onClose={closeOrder} />}
      {pluginId !== null && <PluginModal id={pluginId} cart={cart} setCart={updateCart} session={session} openCart={openCart} openAuth={openAuth} onClose={closePlugin} />}
      {paidOrder && <PaidModal order={paidOrder} onClose={() => setPaidOrder(null)} />}
      {authMode && <AuthModal mode={authMode} setMode={setAuthMode} onClose={closeAuth} onDone={s => { login(s); closeAuth(); if (cart.length) setCartOpen(true); }} />}
    </>
  );
}
