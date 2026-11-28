import { useCallback, useEffect, useState } from 'react';
import { api, brl, imageUrl } from '../api';
import type { CatalogItem, Order } from '../api';
import { ModalBackdrop, useModalBehavior } from '../components/Modal';
import { PixelIcon } from '../components/PixelIcon';
import { label, msg } from '../lib/format';
import { go } from '../router';

// ---------- modal do pedido (mesma estrutura do modal do carrinho) ----------
export function OrderModal({ id, onClose, clearCart, openCart }: { id: number; onClose: () => void; clearCart: () => void; openCart: () => void }) {
  const [order, setOrder] = useState<Order | null>(null);
  const [catalog, setCatalog] = useState<CatalogItem[] | null>(null);
  const [err, setErr] = useState('');
  const [copied, setCopied] = useState(false);

  const load = useCallback(() => api.order(id).then(o => { setOrder(o); setErr(''); }).catch(e => setErr(msg(e))), [id]);
  useEffect(() => { setOrder(null); load(); }, [load]);
  // o catálogo só serve para mostrar a capa de cada plugin; se falhar, usa o ícone pixelado
  useEffect(() => { api.catalog().then(setCatalog).catch(() => setCatalog([])); }, []);
  // Enquanto pendente, pergunta de novo a cada 4 s (o servidor consulta o gateway; não depende de webhook).
  useEffect(() => {
    if (order?.status !== 'PENDING') return;
    const t = setInterval(load, 4000);
    return () => clearInterval(t);
  }, [order?.status, load]);
  // só a compra esvazia o carrinho; depósito não mexe nele
  useEffect(() => { if (order?.status === 'PAID' && order.kind === 'PURCHASE') clearCart(); /* eslint-disable-next-line */ }, [order?.status]);

  useModalBehavior(onClose);

  const deposit = order?.kind === 'DEPOSIT';
  const copy = async () => {
    if (!order) return;
    try { await navigator.clipboard.writeText(order.pixCode ?? ''); setCopied(true); setTimeout(() => setCopied(false), 2000); } catch { /* selecione manualmente */ }
  };
  const simulate = async () => { if (!order) return; try { setOrder(await api.simulatePay(order.id)); } catch (x) { setErr(msg(x)); } };
  const backToCart = () => { onClose(); openCart(); };
  const toBalance = () => { onClose(); go('#/saldo'); };

  return (
    <ModalBackdrop onClose={onClose}>
      <div className={'modal cart-modal' + (!order ? ' is-empty' : '')} role="dialog" aria-modal="true" aria-labelledby="order-title">
        <div className="modal-head">
          <div className="cart-headline">
            <span className="cart-headico"><i className={'fa-solid ' + (deposit ? 'fa-wallet' : 'fa-receipt')} aria-hidden="true" /></span>
            <div>
              <h2 id="order-title">{deposit ? 'Depósito' : 'Pedido'} #{id}</h2>
            </div>
            {order && <span className={'status ' + order.status}>{label(order.status)}</span>}
          </div>
          <button className="icon-btn" onClick={onClose} aria-label="Fechar pedido" autoFocus><i className="fa-solid fa-xmark" aria-hidden="true" /></button>
        </div>

        <div className="modal-body">
          {err && <p className="notice bad" role="alert"><i className="fa-solid fa-circle-exclamation" aria-hidden="true" /> {err}</p>}
          {!order && !err && <p className="muted"><i className="fa-solid fa-spinner fa-spin" aria-hidden="true" /> Carregando…</p>}

          {order && (
            <div className="cart-layout">
              {/* ---------- coluna esquerda: itens ---------- */}
              <div className="cart-main">
                <div className="cart-bar">
                  <strong>{deposit ? 'Depósito de saldo' : order.items.length + (order.items.length === 1 ? ' item' : ' itens') + ' no pedido'}</strong>
                  <span className="muted">{new Date(order.createdAt).toLocaleString('pt-BR')}</span>
                </div>

                <header className="cart-group-head">
                  <h3>CorePlugins</h3>
                  <span className="tag">{deposit ? 'Carteira' : 'Plugins oficiais'}</span>
                </header>
                <section className="cart-group" aria-label={deposit ? 'Depósito' : 'Itens do pedido'}>
                  <ul className="cart-list">
                    {deposit ? (
                      <li>
                        <span className="cart-thumb"><i className="fa-solid fa-wallet" aria-hidden="true" /></span>
                        <div className="cart-info">
                          <span className="cart-name">Saldo na carteira</span>
                          <span className="muted cart-cat">Depósito via PIX</span>
                        </div>
                        <span className="price">{brl(order.totalCents + order.bonusCents)}</span>
                      </li>
                    ) : order.items.map(i => {
                      const p = catalog?.find(c => c.id === i.productId);
                      return (
                        <li key={i.productId}>
                          <span className="cart-thumb">
                            {p && p.images.length > 0
                              ? <img src={imageUrl(p.id, p.images[0])} alt="" loading="lazy" decoding="async" />
                              : <PixelIcon id={i.productId} cat={p?.category ?? ''} />}
                          </span>
                          <div className="cart-info">
                            <span className="cart-name">{i.name}</span>
                            {p?.category && <span className="muted cart-cat">Plugin - {p.category}</span>}
                          </div>
                          <span className="price">{brl(i.priceCents)}</span>
                        </li>
                      );
                    })}
                  </ul>
                </section>
              </div>

              {/* ---------- coluna direita: pagamento ---------- */}
              <aside className="cart-side" aria-label="Pagamento">
                {order.status === 'PENDING' && (order.pixCode || order.pixQrBase64) && (
                  <section className="side-box pix-side">
                    <h3>Pague com PIX</h3>
                    {order.pixQrBase64 && <img className="qr" alt="QR Code PIX" src={'data:image/png;base64,' + order.pixQrBase64} />}
                    {order.pixCode && <div className="pix" tabIndex={0}>{order.pixCode}</div>}
                    <button type="button" className="btn primary block" onClick={copy}><i className={copied ? 'fa-solid fa-check' : 'fa-regular fa-copy'} aria-hidden="true" /> {copied ? 'Copiado!' : 'Copiar código'}</button>
                    {order.simulated && <button type="button" className="btn block" onClick={simulate}>Simular pagamento (modo teste)</button>}
                    <p className="muted small-note">Confirma sozinho assim que o pagamento cair. O pedido expira às {new Date(order.expiresAt).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' })}.</p>
                    {order.simulated && <p className="notice warn">Modo de teste: nenhum dinheiro é cobrado.</p>}
                  </section>
                )}

                {order.status === 'PAID' && (
                  <section className="side-box pix-side">
                    <h3><i className="fa-solid fa-circle-check" aria-hidden="true" /> {deposit ? 'Depósito confirmado!' : order.paidWithBalance ? 'Compra concluída!' : 'Pagamento confirmado!'}</h3>
                    <p>{deposit ? 'O saldo já está na sua carteira.' : 'Seus plugins já estão na sua conta.'}</p>
                    {deposit
                      ? <a className="btn primary block" href="#/saldo" onClick={onClose}><i className="fa-solid fa-wallet" aria-hidden="true" /> Ver meu saldo</a>
                      : <a className="btn primary block" href="#/area" onClick={onClose}>Ir para a Área do Cliente</a>}
                  </section>
                )}

                {order.status === 'CREDITED' && (
                  <section className="side-box pix-side">
                    <h3>Convertido em saldo</h3>
                    <p className="muted">Seu PIX caiu depois de o pedido expirar e o saldo usado nele já tinha sido gasto, então o valor pago foi para o seu saldo.</p>
                    <button type="button" className="btn primary block" onClick={toBalance}>Ver meu saldo</button>
                  </section>
                )}

                {(order.status === 'EXPIRED' || order.status === 'CANCELLED') && (
                  <section className="side-box pix-side">
                    <h3>Pedido inativo</h3>
                    <p className="muted">Este pedido não está mais ativo.{order.balanceCents > 0 && !order.paidWithBalance ? ' O saldo reservado voltou para a sua carteira.' : ''}</p>
                    {deposit
                      ? <button type="button" className="btn primary block" onClick={toBalance}><i className="fa-solid fa-arrow-left" aria-hidden="true" /> Fazer outro depósito</button>
                      : <button type="button" className="btn primary block" onClick={backToCart}><i className="fa-solid fa-arrow-left" aria-hidden="true" /> Voltar ao carrinho</button>}
                  </section>
                )}

                <section className="side-box summary">
                  <h3>Resumo</h3>
                  {deposit ? (
                    <>
                      <div className="row between"><span className="muted">Valor do depósito</span><span>{brl(order.totalCents)}</span></div>
                      {order.bonusCents > 0 && <div className="row between"><span className="muted">Bônus{order.couponCode ? ' (cupom ' + order.couponCode + ')' : ''}</span><span className="disc">+ {brl(order.bonusCents)}</span></div>}
                      <div className="row between total-line"><strong>Saldo a receber</strong><span className="price big">{brl(order.totalCents + order.bonusCents)}</span></div>
                    </>
                  ) : (
                    <>
                      <div className="row between"><span className="muted">Subtotal loja</span><span>{brl(order.subtotalCents)}</span></div>
                      {order.discountCents > 0 && <div className="row between"><span className="muted">Desconto{order.couponCode ? ' (cupom ' + order.couponCode + ')' : ''}</span><span className="disc">− {brl(order.discountCents)}</span></div>}
                      {order.balanceCents > 0 && !order.paidWithBalance && <div className="row between"><span className="muted">Pago com saldo</span><span className="disc">− {brl(order.balanceCents)}</span></div>}
                      <div className="row between total-line"><strong>{order.balanceCents > 0 && !order.paidWithBalance ? 'Total no PIX' : order.paidWithBalance ? 'Total (pago com saldo)' : 'Total'}</strong><span className="price big">{brl(order.totalCents)}</span></div>
                    </>
                  )}
                </section>
              </aside>
            </div>
          )}
        </div>
      </div>
    </ModalBackdrop>
  );
}

export function OrderLoginGate({ openAuth, onClose }: { openAuth: (m: 'login' | 'register') => void; onClose: () => void }) {
  useEffect(() => { openAuth('login'); onClose(); /* eslint-disable-next-line */ }, []);
  return null;
}
