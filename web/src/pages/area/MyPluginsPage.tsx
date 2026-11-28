import { imageUrl } from '../../api';
import type { LibraryItem, ServerView } from '../../api';
import { EmptyBox, PageHead } from '../../components/PageParts';
import { PixelIcon } from '../../components/PixelIcon';
import { useLibraryImages } from './useLibraryImages';

export function MyPluginsPage({ library, servers, ready }: { library: LibraryItem[]; servers: ServerView[]; ready: boolean }) {
  const { catalogImages, imageErr } = useLibraryImages(library, ready);

  return (
    <div className="stack">
      <PageHead icon="fa-puzzle-piece" kicker="Biblioteca" title="Meus plugins">
        <a className="btn" href="#/"><i className="fa-solid fa-cart-plus" aria-hidden="true" /> Comprar mais</a>
      </PageHead>
      {imageErr && <p className="notice bad" role="alert">Não foi possível carregar as imagens do catálogo: {imageErr}</p>}
      {ready && library.length === 0 && (
        <EmptyBox icon="fa-puzzle-piece" text="Você ainda não comprou nenhum plugin.">
          <a className="btn primary" href="#/"><i className="fa-solid fa-cart-plus" aria-hidden="true" /> Ver plugins</a>
        </EmptyBox>
      )}
      <div className="grid">
        {library.map(p => {
          const where = servers.filter(s => s.products.some(g => g.productId === p.id));
          const images = p.images?.length ? p.images : catalogImages[p.id] || [];
          return (
            <article className="card" key={p.id}>
              {images.length > 0 && (
                <a className="cover" href={'#/plugin/' + encodeURIComponent(p.id)} aria-label={'Ver detalhes de ' + p.name}>
                  <img src={imageUrl(p.id, images[0])} alt="" loading="lazy" decoding="async" />
                </a>
              )}
              <div className="card-head">
                {images.length === 0 && <PixelIcon id={p.id} cat={p.category} />}
                <div><h3>{p.name}</h3><p className="muted">{p.category}</p></div>
              </div>
              {/*<p className="muted">versão {p.version}{p.command ? <> · <code className="cmd">{p.command}</code></> : null}</p>*/}
              <div className="row between">
                {where.length > 0
                  ? <span className="status PAID fullw"><i className="fa-solid fa-check" aria-hidden="true" /> Ativo em {where.length} {where.length === 1 ? 'servidor' : 'servidores'}</span>
                  : <span className="status PENDING fullw">Sem servidor</span>}
              </div>
            </article>
          );
        })}
      </div>
    </div>
  );
}
