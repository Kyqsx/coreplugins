import { useEffect, useState } from 'react';
import { api, brl } from '../api';
import type { CatalogItem, Session } from '../api';
import { useModalBehavior, ModalBackdrop } from '../components/Modal';
import { CatTag, PixelIcon } from '../components/PixelIcon';
import { msg } from '../lib/format';
import { Gallery, YouTubeEmbed } from '../pages/PluginPage';

/**
 * Detalhes do plugin em modal, com mídia e informações ao lado do painel de compra.
 */
export function PluginModal({ id, cart, setCart, session, openCart, openAuth, onClose }: {
  id: string;
  cart: string[];
  setCart: (c: string[]) => void;
  session: Session | null;
  openCart: () => void;
  openAuth: (m: 'login' | 'register') => void;
  onClose: () => void;
}) {
  useModalBehavior(onClose);
  const [items, setItems] = useState<CatalogItem[] | null>(null);
  const [owned, setOwned] = useState(false);
  const [err, setErr] = useState('');

  useEffect(() => { api.catalog().then(setItems).catch(e => setErr(msg(e))); }, []);
  useEffect(() => {
    let alive = true;
    if (session) {
      api.library()
        .then(l => { if (alive) setOwned(l.some(i => i.id === id)); })
        .catch(() => { if (alive) setOwned(false); });
    } else {
      setOwned(false);
    }
    return () => { alive = false; };
  }, [session, id]);

  const p = items?.find(x => x.id === id);
  useEffect(() => {
    if (!p) return;
    document.title = p.name + ' — CorePlugins';
    return () => { document.title = 'CorePlugins — plugins para Minecraft'; };
  }, [p]);

  const inCart = !!p && cart.includes(p.id);
  const mcVersions = (p?.mcVersions ?? '').split(',').map(v => v.trim()).filter(Boolean);

  return (
    <ModalBackdrop onClose={onClose}>
      <div className="modal plugin-modal" role="dialog" aria-modal="true" aria-labelledby="plugin-modal-title">
        <div className="modal-head">
          <div className="cart-headline">
            <span className="cart-headico"><i className="fa-solid fa-puzzle-piece" aria-hidden="true" /></span>
            <h2 id="plugin-modal-title">{p ? p.name : 'Detalhes do plugin'}</h2>
          </div>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Fechar detalhes do plugin" autoFocus>
            <i className="fa-solid fa-xmark" aria-hidden="true" />
          </button>
        </div>

        <div className="modal-body">
          {err && <p className="notice bad" role="alert">{err}</p>}
          {items === null && !err && <p className="muted">Carregando…</p>}
          {items !== null && !p && <p className="notice" role="status">Plugin não encontrado. <a href="#/" onClick={onClose}>Ver o catálogo</a></p>}
          {p && (
            <div className="pm-layout">
              <div className="pm-main">
                {p.images.length > 0
                  ? <Gallery productId={p.id} name={p.name} images={p.images} />
                  : <div className="pm-noimg"><PixelIcon id={p.id} cat={p.category} /></div>}
                <div className="pm-intro">
                  <CatTag cat={p.category} />
                  {p.description && <p className="desc">{p.description}</p>}
                  {p.command && <p><code className="cmd">{p.command}</code></p>}
                </div>

                <section className="pm-section" aria-labelledby="pm-ver">
                  <h4 id="pm-ver"><i className="fa-solid fa-code-branch" aria-hidden="true" /> Versões compatíveis</h4>
                  {mcVersions.length > 0
                    ? <ul className="pm-tags">{mcVersions.map(v => <li key={v}>{v}</li>)}</ul>
                    : <p className="muted">Não informado.</p>}
                  <p className="muted">Versão do plugin: {p.version}</p>
                </section>

                {p.youtubeId && (
                  <section className="pm-section" aria-labelledby="pm-vid">
                    <h4 id="pm-vid"><i className="fa-brands fa-youtube" aria-hidden="true" /> Vídeo do plugin</h4>
                    <YouTubeEmbed id={p.youtubeId} title={p.name} />
                  </section>
                )}
              </div>

              <aside className="side-box pm-purchase" aria-label="Comprar plugin">
                <h3>Detalhes da compra</h3>
                <div className="row between pm-price">
                  <span className="muted">Valor</span>
                  <span className="price big">{brl(p.priceCents)}</span>
                </div>
                {owned ? (
                  <p className="pm-owned"><i className="fa-solid fa-check" aria-hidden="true" /> Você já tem este plugin</p>
                ) : (
                  <>
                    <button type="button" className={'btn block ' + (inCart ? '' : 'primary')} onClick={() => setCart(inCart ? cart.filter(x => x !== p.id) : [...cart, p.id])}>
                      {inCart ? <><i className="fa-solid fa-trash" aria-hidden="true" /> Remover do carrinho</> : <><i className="fa-solid fa-cart-plus" aria-hidden="true" /> Adicionar ao carrinho</>}
                    </button>
                    {inCart && <button type="button" className="btn primary block" onClick={openCart}><i className="fa-solid fa-cart-shopping" aria-hidden="true" /> Ver carrinho</button>}
                  </>
                )}
              </aside>
            </div>
          )}
        </div>
      </div>
    </ModalBackdrop>
  );
}
