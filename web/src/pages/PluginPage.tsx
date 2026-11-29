import { useEffect, useState } from 'react';
import { api, brl, imageUrl } from '../api';
import type { CatalogItem, Session } from '../api';
import { CatTag, PixelIcon } from '../components/PixelIcon';
import { Reviews } from '../components/Reviews';
import { msg } from '../lib/format';

// ---------- página do plugin: galeria de imagens + vídeo de showcase ----------
export const YT_RE = /^[A-Za-z0-9_-]{11}$/;

/** Vídeo do YouTube só carrega quando a pessoa clica (rápido e sem cookies do YouTube antes disso). */
export function YouTubeEmbed({ id, title }: { id: string; title: string }) {
  const [on, setOn] = useState(false);
  if (!YT_RE.test(id)) return null;
  if (on) {
    return (
      <iframe className="yt" src={'https://www.youtube-nocookie.com/embed/' + id + '?autoplay=1&rel=0'} title={'Vídeo de showcase: ' + title}
        allow="accelerometer; autoplay; encrypted-media; gyroscope; picture-in-picture; fullscreen" allowFullScreen referrerPolicy="strict-origin-when-cross-origin" />
    );
  }
  return (
    <button type="button" className="yt yt-facade" onClick={() => setOn(true)} aria-label={'Assistir ao vídeo de ' + title}
      style={{ backgroundImage: 'url(https://i.ytimg.com/vi/' + id + '/hqdefault.jpg)' }}>
      <span className="yt-play"><i className="fa-solid fa-play" aria-hidden="true" /></span>
    </button>
  );
}

export function Gallery({ productId, name, images }: { productId: string; name: string; images: number[] }) {
  const [sel, setSel] = useState(0);
  useEffect(() => { setSel(0); }, [productId]);
  const i = Math.min(sel, images.length - 1);
  const go1 = (d: number) => setSel((i + d + images.length) % images.length);
  return (
    <div className="gallery">
      <div className="gallery-main">
        <img src={imageUrl(productId, images[i])} alt={'Imagem ' + (i + 1) + ' de ' + images.length + ' do plugin ' + name} decoding="async" />
        {images.length > 1 && (
          <>
            <button type="button" className="gallery-nav prev" onClick={() => go1(-1)} aria-label="Imagem anterior"><i className="fa-solid fa-chevron-left" aria-hidden="true" /></button>
            <button type="button" className="gallery-nav next" onClick={() => go1(1)} aria-label="Próxima imagem"><i className="fa-solid fa-chevron-right" aria-hidden="true" /></button>
          </>
        )}
      </div>
      {images.length > 1 && (
        <div className="thumbs" role="group" aria-label="Imagens do plugin">
          {images.map((id, n) => (
            <button type="button" key={id} className="thumb" aria-pressed={n === i} aria-label={'Ver imagem ' + (n + 1) + ' de ' + images.length} onClick={() => setSel(n)}>
              <img src={imageUrl(productId, id)} alt="" loading="lazy" decoding="async" />
            </button>
          ))}
        </div>
      )}
    </div>
  );
}

export function PluginPage({ id, cart, setCart, session, openCart, openAuth }: { id: string; cart: string[]; setCart: (c: string[]) => void; session: Session | null; openCart: () => void; openAuth: (m: 'login' | 'register') => void }) {
  const [items, setItems] = useState<CatalogItem[] | null>(null);
  const [owned, setOwned] = useState(false);
  const [err, setErr] = useState('');

  useEffect(() => { api.catalog().then(setItems).catch(e => setErr(msg(e))); }, []);
  useEffect(() => {
    if (session) api.library().then(l => setOwned(l.some(i => i.id === id))).catch(() => undefined);
    else setOwned(false);
  }, [session, id]);

  const p = items?.find(x => x.id === id);
  useEffect(() => {
    if (!p) return;
    document.title = p.name + ' — CorePlugins';
    return () => { document.title = 'CorePlugins — plugins para Minecraft'; };
  }, [p]);

  const inCart = !!p && cart.includes(p.id);
  return (
    <div className="stack">
      {err && <p className="notice bad" role="alert">{err}</p>}
      {items === null && !err && <p className="muted">Carregando…</p>}
      {items !== null && !p && <p className="notice" role="status">Plugin não encontrado. <a href="#/">Ver o catálogo</a></p>}
      {p && (
        <div className="plugin-page">
          <div className="plugin-media">
            {p.images.length > 0 && <Gallery productId={p.id} name={p.name} images={p.images} />}
            {p.youtubeId && <YouTubeEmbed id={p.youtubeId} title={p.name} />}
            {p.images.length === 0 && !p.youtubeId && <div className="card"><div className="card-head"><PixelIcon id={p.id} cat={p.category} /><p className="muted">Este plugin ainda não tem imagens nem vídeo.</p></div></div>}
          </div>
          <aside className="card plugin-buy" aria-label="Comprar">
            <CatTag cat={p.category} />
            <h1>{p.name}</h1>
            {p.description && <p className="desc">{p.description}</p>}
            {p.command && <p><code className="cmd">{p.command}</code></p>}
            <p className="muted">versão {p.version}</p>
            <div className="row between">
              <span className="price">{brl(p.priceCents)}</span>
              {owned ? <span className="btn primary owned"><i className="fa-solid fa-check" aria-hidden="true" /> Você já tem</span> : (
                <button className={'btn ' + (inCart ? '' : 'primary')} onClick={() => setCart(inCart ? cart.filter(x => x !== p.id) : [...cart, p.id])}>
                  {inCart ? <><i className="fa-solid fa-trash" aria-hidden="true" /> Remover</> : <><i className="fa-solid fa-cart-plus" aria-hidden="true" /> Adicionar</>}
                </button>
              )}
            </div>
            {inCart && !owned && <button type="button" className="btn primary" onClick={openCart}><i className="fa-solid fa-cart-shopping" aria-hidden="true" /> Ver carrinho</button>}
          </aside>
        </div>
      )}
      {p && <Reviews productId={p.id} productName={p.name} session={session} openAuth={openAuth} />}
    </div>
  );
}
