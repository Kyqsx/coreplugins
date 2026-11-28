import { useEffect, useState } from 'react';
import { api, brl, imageUrl } from '../api';
import type { CatalogItem, Order, Quote, Session } from '../api';
import { ModalBackdrop, useModalBehavior } from '../components/Modal';
import { PixelIcon } from '../components/PixelIcon';
import { msg } from '../lib/format';
import { go } from '../router';

export function CartModal({ cart, setCart, session, onClose, openAuth, order, setOrder, orderItems, setOrderItems }: { cart: string[]; setCart: (c: string[]) => void; session: Session | null; onClose: () => void; openAuth: (m: 'login' | 'register') => void; order: Order | null; setOrder: (o: Order | null) => void; orderItems: CatalogItem[]; setOrderItems: (i: CatalogItem[]) => void }) {
  const [catalog, setCatalog] = useState<CatalogItem[] | null>(null);
  const [quote, setQuote] = useState<Quote | null>(null);
  const [couponInput, setCouponInput] = useState('');
  const [coupon, setCoupon] = useState('');
  const [couponErr, setCouponErr] = useState('');
  const [err, setErr] = useState('');
  const [wantBalance, setWantBalance] = useState(false);
  const [busy, setBusy] = useState(false);
  // pedido criado (vem do App): o PIX (QR + copia e cola) aparece no side-box do modal
  useEffect(() => { api.catalog().then(setCatalog).catch(e => setErr(msg(e))); }, []);

  useModalBehavior(onClose);

  useEffect(() => {
    if (!session || cart.length === 0) { setQuote(null); return; }
    let alive = true;
    api.quote(cart, coupon || null).then(q => { if (alive) { setQuote(q); setErr(''); } }).catch(e => {
      if (!alive) return;
      if (coupon) { setCouponErr(msg(e)); setCoupon(''); } else setErr(msg(e));
    });
    return () => { alive = false; };
  }, [cart, coupon, session]);

  const cartItems = (catalog ?? []).filter(p => cart.includes(p.id));
  // com pedido criado, a coluna de itens continua mostrando o que foi comprado (mesmo depois de o carrinho esvaziar)
  const items = order && order.status === 'PENDING' ? orderItems : cartItems;
  // pagamento aprovado: o carrinho já foi esvaziado, então a coluna de itens mostra o carrinho vazio
  const paid = order?.status === 'PAID' || order?.status === 'CREDITED';
  const localTotal = items.reduce((s, p) => s + p.priceCents, 0);
  const subtotal = quote?.subtotalCents ?? localTotal;
  const discount = quote?.discountCents ?? 0;
  const total = quote?.totalCents ?? localTotal;
  const balance = quote?.balanceCents ?? 0;
  const canBalance = !!session && total > 0 && balance > 0;
  const useBalance = wantBalance && canBalance;
  const balanceUsed = useBalance ? Math.min(balance, total) : 0;
  const pixPart = total - balanceUsed;
  const fullBalance = useBalance && pixPart === 0;

  const applyCoupon = () => { const c = couponInput.trim(); if (!c) return; setCouponErr(''); setCoupon(c); };
  const clearCoupon = () => { setCoupon(''); setCouponInput(''); setCouponErr(''); };

  const pay = async () => {
    if (!session) { onClose(); openAuth('login'); return; }
    setErr(''); setBusy(true);
    try { const o = await api.checkout(items.map(p => p.id), coupon || null, useBalance); setOrderItems(items); setOrder(o); }
    catch (x) { setErr(msg(x)); }
    finally { setBusy(false); }
  };

  const empty = catalog !== null && items.length === 0 && !order;

  return (
    <ModalBackdrop onClose={onClose}>
      <div className={'modal cart-modal' + (empty && !order ? ' is-empty' : '')} role="dialog" aria-modal="true" aria-labelledby="cart-title">
        <div className="modal-head">
          <div className="cart-headline">
            <span className="cart-headico"><i className="fa-solid fa-cart-shopping" aria-hidden="true" /></span>
            <div>
              <h2 id="cart-title">Carrinho</h2>
            </div>
          </div>
          <button className="icon-btn" onClick={onClose} aria-label="Fechar carrinho" autoFocus><i className="fa-solid fa-xmark" aria-hidden="true" /></button>
        </div>

        <div className="modal-body">
          {err && <p className="notice bad" role="alert"><i className="fa-solid fa-circle-exclamation" aria-hidden="true" /> {err}</p>}
          {catalog === null && !err && <p className="muted"><i className="fa-solid fa-spinner fa-spin" aria-hidden="true" /> Carregando…</p>}


          {empty && !order && (
            <div className="cart-empty">
              <i className="fa-solid fa-cart-shopping" aria-hidden="true" />
              <p className="muted">Seu carrinho está vazio.</p>
              <button className="btn primary" onClick={() => { onClose(); go('#/'); }}><i className="fa-solid fa-puzzle-piece" aria-hidden="true" /> Ver plugins</button>
            </div>
          )}

          {(items.length > 0 || order) && (
            <div className="cart-layout">
              {/* ---------- coluna esquerda: itens ---------- */}
              <div className="cart-main">
                {paid ? (
                  <div className="cart-empty">
                    <i className="fa-solid fa-cart-shopping" aria-hidden="true" />
                    <p className="muted">Seu carrinho está vazio.</p>
                  </div>
                ) : (<>
                  <div className="cart-bar">
                    <strong>{items.length === 0 ? 'Carrinho vazio' : items.length + (items.length === 1 ? ' item' : ' itens') + ' no carrinho'}</strong>
                    <button type="button" className="link-danger" disabled={!!order} onClick={() => setCart([])}>Limpar tudo</button>
                  </div>

                  <header className="cart-group-head">
                    <h3>CorePlugins</h3>
                    <span className="tag">Plugins oficiais</span>
                  </header>
                  <section className="cart-group" aria-label="Itens do carrinho">
                    <ul className="cart-list">
                      {items.map(p => (
                        <li key={p.id}>
                          <span className="cart-thumb">
                            {p.images.length > 0
                              ? <img src={imageUrl(p.id, p.images[0])} alt="" loading="lazy" decoding="async" />
                              : <PixelIcon id={p.id} cat={p.category} />}
                          </span>
                          <div className="cart-info">
                            <span className="cart-name">{p.name}</span>
                            {p.category && <span className="muted cart-cat">Plugin - {p.category}</span>}
                          </div>
                          <span className="price">{brl(p.priceCents)}</span>
                          <button className="icon-btn danger" disabled={!!order} onClick={() => setCart(cart.filter(x => x !== p.id))} aria-label={'Remover ' + p.name} title="Remover"><i className="fa-solid fa-trash" aria-hidden="true" /></button>
                        </li>
                      ))}
                    </ul>
                  </section>
                </>)}
              </div>

              {/* ---------- coluna direita: pagamento ---------- */}
              <aside className="cart-side" aria-label="Pagamento">
                {order ? (
                  <PixSide order={order} setOrder={setOrder} onClose={onClose} onBack={() => setOrder(null)} />
                ) : (<>
                  {total > 0 && (
                    <section className="side-box">
                      <h3>Forma de pagamento</h3>



                      <div className="pay-grid">
                        <button type="button" className={'pay-opt balance' + (useBalance ? ' on' : '')} role="switch" aria-checked={useBalance}
                          disabled={!canBalance} onClick={() => setWantBalance(v => !v)}>
                          <span><b>Usar saldo</b><small>{session ? brl(balance) + (balance > 0 && balance < total ? ' · o resto vai no PIX' : '') : 'Entre para usar'}</small></span>
                          <span className="radio" aria-hidden="true" />
                        </button>
                        <button type="button" className={'pay-opt' + (pixPart > 0 ? ' on' : '')} disabled={fullBalance || total === 0} aria-pressed={pixPart > 0} onClick={() => setWantBalance(false)}>
                          <i className="fa-brands fa-pix" aria-hidden="true" /> PIX{balanceUsed > 0 && pixPart > 0 ? ' (restante)' : ''}
                        </button>
                      </div>

                      {total === 0 && <p className="muted small-note">Total zerado: não é preciso pagar, é só finalizar o pedido.</p>}
                    </section>
                  )}

                  {session && (
                    <section className="side-box">
                      <h3>Cupom de desconto</h3>
                      {quote?.couponCode ? (
                        <div className="coupon-applied"><span><i className="fa-solid fa-ticket" aria-hidden="true" /> Cupom <b>{quote.couponCode}</b> aplicado</span>
                          <button className="icon-btn" onClick={clearCoupon} aria-label="Remover cupom" title="Remover cupom"><i className="fa-solid fa-xmark" aria-hidden="true" /></button></div>
                      ) : (
                        <div className="row nowrap">
                          <input type="text" value={couponInput} onChange={e => setCouponInput(e.target.value)} onKeyDown={e => { if (e.key === 'Enter') applyCoupon(); }} placeholder="Digite seu cupom" aria-label="Cupom de desconto" maxLength={32} autoCapitalize="characters" style={{ flex: 1, minWidth: 0 }} />
                          <button className="btn small" onClick={applyCoupon} disabled={!couponInput.trim()}>Aplicar</button>
                        </div>
                      )}
                      {couponErr && <p className="notice bad" role="alert">{couponErr}</p>}
                    </section>
                  )}

                  <section className="side-box summary">
                    <h3>Resumo</h3>
                    <div className="row between"><span className="muted">Subtotal loja</span><span>{brl(subtotal)}</span></div>
                    {discount > 0 && <div className="row between"><span className="muted">Desconto ({quote?.couponCode})</span><span className="disc">− {brl(discount)}</span></div>}
                    <div className="row between"><span className="muted">Total</span><span>{brl(total)}</span></div>
                    {balanceUsed > 0 && <div className="row between"><span className="muted">Pago com saldo</span><span className="disc">− {brl(balanceUsed)}</span></div>}
                    <div className="row between total-line"><strong>{balanceUsed > 0 ? 'Total no PIX' : 'Total a pagar'}</strong><span className="price big">{brl(pixPart)}</span></div>
                  </section>

                  <button className="btn primary block" onClick={pay} disabled={busy}>
                    {busy
                      ? <><i className="fa-solid fa-spinner fa-spin" aria-hidden="true" /> Finalizando…</>
                      : !session ? <><i className="fa-solid fa-right-to-bracket" aria-hidden="true" /> Entrar para pagar</>
                        : total === 0 ? <><i className="fa-solid fa-check" aria-hidden="true" /> Finalizar pedido</>
                          : <>Finalizar compra</>}
                  </button>
                  <button type="button" className="link-continue" onClick={() => { onClose(); go('#/'); }}>Continuar comprando</button>
                </>)}
              </aside>
            </div>
          )}
        </div>
      </div>
    </ModalBackdrop>
  );
}

// ---------- side-box do PIX (dentro do modal do carrinho) ----------
export function PixSide({ order, setOrder, onClose, onBack }: { order: Order; setOrder: (o: Order) => void; onClose: () => void; onBack: () => void }) {
  const [copied, setCopied] = useState(false);
  const [err, setErr] = useState('');

  const copy = async () => {
    try { await navigator.clipboard.writeText(order.pixCode ?? ''); setCopied(true); setTimeout(() => setCopied(false), 2000); } catch { /* selecione manualmente */ }
  };
  const simulate = async () => { try { setOrder(await api.simulatePay(order.id)); } catch (x) { setErr(msg(x)); } };

  if (order.status === 'PENDING' && (order.pixCode || order.pixQrBase64)) {
    return (
      <section className="side-box pix-side">
        <h3>Pedido #{order.id}</h3>
        {order.pixQrBase64 && <img className="qr" alt="QR Code PIX" src={'data:image/png;base64,' + order.pixQrBase64} />}
        {order.pixCode && <div className="pix" tabIndex={0}>{order.pixCode}</div>}
        <button type="button" className="btn primary block" onClick={copy}><i className={copied ? 'fa-solid fa-check' : 'fa-regular fa-copy'} aria-hidden="true" /> {copied ? 'Copiado!' : 'Copiar código'}</button>
        {order.simulated && <button type="button" className="btn block" onClick={simulate}>Simular pagamento (modo teste)</button>}
        {err && <p className="notice bad" role="alert">{err}</p>}
      </section>
    );
  }
  // sem PIX para mostrar: convertido em saldo, expirado ou cancelado (o pago abre o PaidModal)
  return (
    <section className="side-box pix-side">
      <h3>Pedido #{order.id}</h3>
      {order.status === 'CREDITED' && (
        <><p><strong>Valor convertido em saldo.</strong></p>
          <a className="btn primary block" href="#/saldo" onClick={onClose}>Ver meu saldo</a></>
      )}
      {(order.status === 'EXPIRED' || order.status === 'CANCELLED') && (
        <><p className="muted">Este pedido não está mais ativo.</p>
          <button type="button" className="btn primary block" onClick={onBack}>Voltar ao carrinho</button></>
      )}
      {order.status === 'PENDING' && <p className="muted">Pedido registrado.</p>}
    </section>
  );
}
