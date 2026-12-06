import { useEffect, useState } from 'react';
import { api, brl, downloadLoader } from '../../api';
import type { CheckinView, LibraryItem, LoaderInfo, Selection, ServerView, UpdateItem } from '../../api';
import { EmptyBox, PageHead, SecHead } from '../../components/PageParts';
import { ServerPluginThumb, UpdatePluginThumb } from '../../components/PluginThumbs';
import { dateBR, msg, serverName } from '../../lib/format';

/** Início: check-in diário + download do loader, plugins sem servidor e novidades. */
export function AreaHome({ library, servers, ready, onAssigned }: { library: LibraryItem[]; servers: ServerView[]; ready: boolean; onAssigned: (s: ServerView) => void }) {
  return (
    <div className="stack">
      <PageHead icon="fa-house" kicker="Visão geral" title="Início" />
      <div className="dash-top">
        <CheckinCard />
        <LoaderCard />
      </div>
      {/* <UnassignedSection library={library} servers={servers} ready={ready} onAssigned={onAssigned} /> */}
      <UpdatesSection />
    </div>
  );
}

export function CheckinCard() {
  const [c, setC] = useState<CheckinView | null>(null);
  const [err, setErr] = useState('');
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    let alive = true;
    api.checkin().then(v => { if (alive) setC(v); }).catch(e => { if (alive) setErr(msg(e)); });
    return () => { alive = false; };
  }, []);

  const claim = async () => {
    setErr(''); setNote(''); setBusy(true);
    try {
      const r = await api.claimCheckin();
      setNote(r.rewardCents > 0 ? '+' + brl(r.rewardCents) + ' adicionados ao seu saldo!' : 'Check-in feito!');
      window.dispatchEvent(new Event('coreplugins-balance'));
    } catch (e) { setErr(msg(e)); }
    try { setC(await api.checkin()); } catch { /* mantém o que está na tela */ }
    setBusy(false);
  };

  return (
    <article className="card checkin">
      <SecHead icon="fa-calendar-check" title="Check-in diário">
        {c?.enabled && <span className="kicker streak-k"><i className="fa-solid fa-fire" aria-hidden="true" /> {c.streak} {c.streak === 1 ? 'dia seguido' : 'dias seguidos'}</span>}
      </SecHead>
      {!c && !err && <p className="muted">Carregando…</p>}
      {c && !c.enabled && <p className="muted">O check-in diário está desativado no momento.</p>}
      {c?.enabled && <>
        <ol className="checkin-days" aria-label="Prêmio de cada dia da sequência">
          {c.rewardsCents.map((r, i) => {
            const day = i + 1;
            const done = c.claimedToday ? day <= c.dayInCycle : day < c.dayInCycle;
            const today = !c.claimedToday && day === c.dayInCycle;
            return (
              <li key={i} className={(done ? 'done ' : '') + (today ? 'today' : '')}>
                <span className="d">Dia {day}</span>
                <b>{r > 0 ? brl(r) : '—'}</b>
                {done && <i className="fa-solid fa-check" role="img" aria-label="resgatado" />}
              </li>
            );
          })}
        </ol>
        <div className="row">
          <button className="btn primary fullw" onClick={claim} disabled={busy || c.claimedToday}>
            {c.claimedToday
              ? <><i className="fa-solid fa-check" aria-hidden="true" /> Check-in feito hoje</>
              : busy ? <><i className="fa-solid fa-spinner fa-spin" aria-hidden="true" /> Resgatando…</>
              : <><i className="fa-solid fa-gift" aria-hidden="true" /> Fazer check-in{c.todayRewardCents > 0 ? ' (+' + brl(c.todayRewardCents) + ')' : ''}</>}
          </button>
        </div>
      </>}
      {note && <p className="notice" role="status">{note}</p>}
      {err && <p className="notice bad" role="alert">{err}</p>}
    </article>
  );
}

/** Download do loader, no formato do bloco "Pronto para decolar?" da home. */
export function LoaderCard() {
  const [info, setInfo] = useState<LoaderInfo | null>(null);
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState('');

  useEffect(() => {
    let alive = true;
    api.loaderInfo().then(i => { if (alive) setInfo(i); }).catch(() => { if (alive) setInfo({ available: false, sizeBytes: 0, updatedAt: null }); });
    return () => { alive = false; };
  }, []);

  const download = async () => {
    setErr(''); setBusy(true);
    try { await downloadLoader(); } catch (e) { setErr(msg(e)); }
    setBusy(false);
  };

  return (
    <article className="card cta loader-cta">
      <div>
        <div><span className="kicker-sm">Instalação</span><h3>CorePlugins</h3></div>
        <p className="muted">O único que você instala. Coloque na pasta <code>plugins/</code>, reinicie e cadastre o servidor em <a href="#/area/servidores">Servidores</a>.</p>
        <button className="btn primary block" onClick={download} disabled={busy || !info?.available}>
          {busy ? <><i className="fa-solid fa-spinner fa-spin" aria-hidden="true" /> Baixando…</> : <><i className="fa-solid fa-download" aria-hidden="true" /> Baixar corePlugins.jar</>}
        </button>
        {info && !info.available && <p className="muted small-note center">Download indisponível no momento.</p>}
        {err && <p className="notice bad" role="alert">{err}</p>}
      </div>
    </article>
  );
}

/** Plugins comprados que ainda não estão marcados em nenhum servidor, com atribuição rápida. */
export function UnassignedSection({ library, servers, ready, onAssigned }: { library: LibraryItem[]; servers: ServerView[]; ready: boolean; onAssigned: (s: ServerView) => void }) {
  const [note, setNote] = useState('');
  const used = new Set(servers.flatMap(s => s.products.map(p => p.productId)));
  const free = library.filter(p => !used.has(p.id));
  const assigned = (s: ServerView, p: LibraryItem) => {
    onAssigned(s);
    setNote(p.name + ' atribuído a ' + serverName(s) + '. Vale em até 30 min; para aplicar já, rode /coreplugins reload no servidor.');
  };
  return (
    <section className="stack">
      <SecHead icon="fa-box-open" title="Plugins sem servidor">
        {free.length > 0 && <span className="tag">{free.length} {free.length === 1 ? 'pendente' : 'pendentes'}</span>}
      </SecHead>
      {ready && library.length === 0 && (
        <EmptyBox icon="fa-puzzle-piece" text="Você ainda não comprou nenhum plugin.">
          <a className="btn primary" href="#/"><i className="fa-solid fa-cart-plus" aria-hidden="true" /> Ver plugins</a>
        </EmptyBox>
      )}
      {ready && library.length > 0 && free.length === 0 && (
        <article className="card assigned-empty" role="status">
          <i className="fa-solid fa-circle-check" aria-hidden="true" />
          <p>Todos os seus plugins já estão atribuídos a um servidor.</p>
        </article>
      )}
      {free.length > 0 && <p className="muted">Estes plugins são seus, mas ainda não rodam em nenhum servidor.</p>}
      {note && <p className="notice" role="status">{note}</p>}
      <ul className="news-list unassigned-list">{free.map(p => <li key={p.id}><UnassignedCard plugin={p} servers={servers} onAssigned={s => assigned(s, p)} /></li>)}</ul>
    </section>
  );
}

export function UnassignedCard({ plugin, servers, onAssigned }: { plugin: LibraryItem; servers: ServerView[]; onAssigned: (s: ServerView) => void }) {
  const [sid, setSid] = useState('');
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState('');
  const chosen = sid !== '' ? sid : (servers.length === 1 ? String(servers[0].id) : '');

  const assign = async () => {
    const s = servers.find(x => String(x.id) === chosen);
    if (!s) return;
    setErr(''); setBusy(true);
    try {
      // o servidor troca a lista inteira: manda o que já estava marcado + este plugin (versão vazia = a mais recente)
      const keep: Selection[] = s.products.map(g => ({ productId: g.productId, version: g.version }));
      onAssigned(await api.setProducts(s.id, [...keep, { productId: plugin.id, version: null }]));
    } catch (e) { setErr(msg(e)); setBusy(false); }
  };

  return (
    <article className="card news-card unassigned-card">
      <span className="cart-thumb">
        <ServerPluginThumb productId={plugin.id} category={plugin.category} images={plugin.images ?? []} />
      </span>
      <div className="cart-info">
        <div className="news-head">
          <span className="cart-name">{plugin.name}</span>
          <span className="ver">v{plugin.version.replace(/^v/i, '')}</span>
          <span className="status PENDING">Sem servidor</span>
        </div>
        <span className="muted cart-cat">{plugin.category || 'Sem categoria'}</span>
        {plugin.command && <span className="muted cart-cat">Comando: <code className="cmd">{plugin.command}</code></span>}
        {servers.length === 0
          ? <a className="btn" href="#/area/servidores"><i className="fa-solid fa-plus" aria-hidden="true" /> Cadastrar um servidor</a>
          : (
            <div className="row assign">
              <select aria-label={'Servidor para ' + plugin.name} value={chosen} onChange={e => setSid(e.target.value)}>
                {servers.length > 1 && <option value="">Escolher servidor…</option>}
                {servers.map(s => <option key={s.id} value={String(s.id)}>{serverName(s)}</option>)}
              </select>
              <button className="btn primary small" disabled={busy || chosen === ''} onClick={assign}>{busy ? 'Atribuindo…' : 'Atribuir'}</button>
            </div>
          )}
        {err && <p className="notice bad" role="alert">{err}</p>}
      </div>
    </article>
  );
}

export function UpdatesSection() {
  const [items, setItems] = useState<UpdateItem[] | null>(null);
  const [err, setErr] = useState('');
  useEffect(() => {
    let alive = true;
    api.updates().then(u => { if (alive) setItems(u); }).catch(e => { if (alive) setErr(msg(e)); });
    return () => { alive = false; };
  }, []);
  return (
    <section className="stack">
      <SecHead icon="fa-newspaper" title="Novidades dos plugins"></SecHead>
      {err && <p className="notice bad" role="alert">{err}</p>}
      {items === null && !err && <p className="muted">Carregando…</p>}
      {items !== null && items.length === 0 && <EmptyBox icon="fa-newspaper" text="Nenhuma atualização por enquanto." />}
      {items !== null && items.length > 0 && (
        <ul className="news-list">
          {items.map(u => (
            <li key={u.productId + '@' + u.version}>
              <article className="card news-card">
                <span className="cart-thumb">
                  <UpdatePluginThumb productId={u.productId} category={u.category} imageId={u.imageId} />
                </span>
                <div className="cart-info">
                  <div className="news-head">
                    <span className="cart-name">{u.productName}</span>
                    <span className="ver">v{u.version.replace(/^v/i, '')}</span>
                    {u.latest && <span className="status PAID">mais recente</span>}
                  </div>
                  <span className="muted cart-cat">{dateBR(u.createdAt)}</span>
                  {u.changelog ? <p className="changelog">{u.changelog}</p> : <p className="muted cart-cat">Sem notas para esta versão.</p>}
                </div>
              </article>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
