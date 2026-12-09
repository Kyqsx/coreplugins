import { useEffect, useState } from 'react';
import { api, brl, imageUrl } from '../api';
import type { CatalogItem, Session } from '../api';
import { categoriesOf, setCategories, setCategoryFilter, useCatalogFilter } from '../lib/catalogFilter';
import { msg } from '../lib/format';
import { art, useXmas } from '../lib/xmas';

// ---------- vitrine ----------
export function HomePage({ cart, setCart, session, openCart, openAuth }: { cart: string[]; setCart: (c: string[]) => void; session: Session | null; openCart: () => void; openAuth: (m: 'login' | 'register') => void }) {
  const [items, setItems] = useState<CatalogItem[] | null>(null);
  const [owned, setOwned] = useState<Set<string>>(new Set());
  const [err, setErr] = useState('');
  const { filter: stored } = useCatalogFilter();
  const xmas = useXmas();

  useEffect(() => { api.catalog().then(setItems).catch(e => setErr(msg(e))); }, []);
  useEffect(() => {
    if (session) api.library().then(l => setOwned(new Set(l.map(i => i.id)))).catch(() => undefined);
    else setOwned(new Set());
  }, [session]);

  const cats = categoriesOf(items ?? []);
  useEffect(() => { if (items) setCategories(categoriesOf(items)); }, [items]);
  // se a categoria escolhida deixou de existir, mostra tudo
  const filter = cats.includes(stored) ? stored : '';
  const setFilter = setCategoryFilter;
  const shown = (items ?? []).filter(p => !filter || p.category === filter);

  return (
    <div className="stack">
      <section className="sky" aria-label="Apresentação">
        <div className="sky-art" aria-hidden="true">
          <img className="sun" src="/art/sun.svg" alt="" />
          <img className="cloud c1" src="/art/cloud.svg" alt="" />
          <img className="cloud c2" src="/art/cloud2.svg" alt="" />
          <img className="cloud c3" src="/art/cloud.svg" alt="" />
          <img className="isle small" src="/art/island-small.svg" alt="" />
          <img className="isle big" src={art('island-big', xmas)} alt="" />
        </div>
        <div className="sky-copy">
          <h1>Plugins para seu servidor de <span>minecraft</span></h1>
          <p className="lead">Plugins para criar um servidor único e personalizado.</p>
          <div className="row"><a className="btn primary" href="#catalogo" onClick={e => { e.preventDefault(); document.getElementById('catalogo')?.scrollIntoView({ behavior: 'smooth' }); }}>Ver plugins</a></div>
        </div>
      </section>

      <ul className="perks" aria-label="Diferenciais">
        <li><b>Entrega automática</b><span>Pagou, liberou. Sem esperar ninguém.</span></li>
        <li><b>Licença por IP</b><span>Seu plugin fica preso ao seu servidor.</span></li>
        <li><b>Atualizações</b><span>Escolha a versão ou acompanhe a mais recente.</span></li>
        <li><b>Pagamento via PIX</b><span>Aprovação na hora, direto no site.</span></li>
      </ul>

      <section className="how" aria-label="Como funciona">
        <h2>Como funciona</h2>
        <ol className="steps">
          <li><h3>Escolha e pague</h3><p className="muted">Adicione os plugins ao carrinho e pague com PIX.</p></li>
          <li><h3>Cadastre o servidor</h3><p className="muted">Na Área do Cliente, informe o IP:porta onde ele roda.</p></li>
          <li><h3>Marque os plugins</h3><p className="muted">Selecione quais plugins cada servidor vai usar e clique em Atualizar.</p></li>
          <li><h3>Instale o corePlugins.jar</h3><p className="muted">Um único jar na pasta plugins. Ele cuida do resto.</p></li>
        </ol>
      </section>

      <h2 id="catalogo" className="section-title">Plugins disponíveis</h2>
      {items !== null && cats.length > 1 && (
        <div className="chips" role="group" aria-label="Filtrar por categoria">
          <button className={'chip' + (filter === '' ? ' on' : '')} onClick={() => setFilter('')}>Todos</button>
          {cats.map(c => <button key={c} className={'chip' + (filter === c ? ' on' : '')} onClick={() => setFilter(c)}>{c}</button>)}
        </div>
      )}
      {err && <p className="notice bad" role="alert">{err}</p>}
      {items === null && !err && <p className="muted">Carregando…</p>}
      {items !== null && items.length === 0 && <p className="muted">Nenhum plugin à venda ainda.</p>}
      <div className="grid">
        {shown.map(p => {
          const inCart = cart.includes(p.id);
          const has = owned.has(p.id);
          return (
            <article className="card" key={p.id}>
              {p.images.length > 0 && (
                <a className="cover" href={'#/plugin/' + encodeURIComponent(p.id)} aria-label={'Ver detalhes de ' + p.name}>
                  <img src={imageUrl(p.id, p.images[0])} alt="" loading="lazy" decoding="async" />
                </a>
              )}
              <div className="card-head">
                <div><h3><a className="card-title" href={'#/plugin/' + encodeURIComponent(p.id)}>{p.name}</a></h3>
                  <p className="desc">{p.category}</p></div>
              </div>
              <div className="row between">
                <span className="price">{brl(p.priceCents)}</span>
                {has ? <span className="btn primary owned"><i className="fa-solid fa-check" aria-hidden="true" /> Você já tem</span> : (
                  <button className={'btn ' + (inCart ? '' : 'primary')} onClick={() => setCart(inCart ? cart.filter(x => x !== p.id) : [...cart, p.id])}>
                    {inCart ? <><i className="fa-solid fa-trash" aria-hidden="true" /> Remover</> : <><i className="fa-solid fa-cart-plus" aria-hidden="true" /> Adicionar</>}
                  </button>
                )}
              </div>
            </article>
          );
        })}
      </div>

      <section className="cta" aria-label="Chamada final">
        <img className="cta-isle" src={art('island-house', xmas)} alt="" />
        <div>
          <h2>Pronto para decolar?</h2>
          <p className="muted">Crie sua conta, compre o primeiro plugin e deixe o servidor rodando em minutos.</p>
          <div className="row" style={{ marginTop: 14 }}>{!session && <button type="button" className="btn primary" onClick={() => openAuth('register')}><i className="fa-solid fa-user-plus" aria-hidden="true" /> Criar conta grátis</button>}<button type="button" className="btn" onClick={openCart}><i className="fa-solid fa-cart-shopping" aria-hidden="true" /> Ver carrinho</button></div>
        </div>
      </section>
    </div>
  );
}
