import { useEffect, useState } from 'react';
import { api } from '../../api';
import type { LibraryItem, Selection, ServerView } from '../../api';
import { EmptyBox, PageHead } from '../../components/PageParts';
import { ServerPluginThumb } from '../../components/PluginThumbs';
import { msg } from '../../lib/format';
import { useLibraryImages } from './useLibraryImages';

export function ServersPage({ library, servers, ready, replace, onAdded, onDeleted }: { library: LibraryItem[]; servers: ServerView[]; ready: boolean; replace: (s: ServerView) => void; onAdded: (s: ServerView) => void; onDeleted: (id: number) => void }) {
  const { catalogImages, imageErr } = useLibraryImages(library, ready);

  return (
    <div className="stack">
      <PageHead icon="fa-server" kicker="Licenças" title="Servidores" />
      {imageErr && <p className="notice bad" role="alert">Não foi possível carregar as imagens do catálogo: {imageErr}</p>}
      <div className="cart-layout">
        <div className="cart-main">
          <div className="cart-bar">
            <span className="muted">Informe o IP e a porta exatos do servidor (a porta do <code>server.properties</code>). A licença vale para esse IP:porta.</span>
          </div>
          {ready && servers.length === 0 && <EmptyBox icon="fa-server" text="Nenhum servidor cadastrado ainda. Adicione o primeiro ao lado." />}
          {servers.map(s => <ServerCard key={s.id} server={s} library={library} catalogImages={catalogImages} onChange={replace} onDelete={onDeleted} />)}
        </div>
        <aside className="cart-side" aria-label="Adicionar servidor">
          <AddServer onAdded={onAdded} />
        </aside>
      </div>
    </div>
  );
}

export function AddServer({ onAdded }: { onAdded: (s: ServerView) => void }) {
  const [ip, setIp] = useState('');
  const [port, setPort] = useState('25565');
  const [lbl, setLbl] = useState('');
  const [err, setErr] = useState('');
  const [busy, setBusy] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErr(''); setBusy(true);
    try { onAdded(await api.createServer(ip, Number(port), lbl)); setIp(''); setLbl(''); }
    catch (x) { setErr(msg(x)); }
    finally { setBusy(false); }
  };

  return (
    <form className="side-box" onSubmit={submit} aria-label="Adicionar servidor">
      <h3><i className="fa-solid fa-plus" aria-hidden="true" /> Adicionar servidor</h3>
      <label className="f">IP<input type="text" value={ip} onChange={e => setIp(e.target.value)} placeholder="127.0.0.1" required /></label>
      <label className="f">Porta<input type="number" min={1} max={65535} value={port} onChange={e => setPort(e.target.value)} required /></label>
      <label className="f">Apelido <span className="muted">(opcional)</span><input type="text" value={lbl} onChange={e => setLbl(e.target.value)} maxLength={60} /></label>
      {err && <p className="notice bad" role="alert">{err}</p>}
      <button className="btn primary block" disabled={busy}>{busy ? 'Adicionando…' : 'Adicionar'}</button>
    </form>
  );
}

/** productId -> versão escolhida ('' = acompanhar a mais recente). Só os plugins marcados têm entrada. */
export type Picks = Record<string, string>;

export const picksOf = (s: ServerView): Picks => Object.fromEntries(s.products.map(p => [p.productId, p.version ?? '']));

export function ServerCard({ server, library, catalogImages, onChange, onDelete }: { server: ServerView; library: LibraryItem[]; catalogImages: Record<string, number[]>; onChange: (s: ServerView) => void; onDelete: (id: number) => void }) {
  const [confirmDel, setConfirmDel] = useState(false);
  const [sel, setSel] = useState<Picks>(picksOf(server));
  const [ip, setIp] = useState(server.ip);
  const [port, setPort] = useState(String(server.port));
  const [note, setNote] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => { setSel(picksOf(server)); setIp(server.ip); setPort(String(server.port)); }, [server]);

  const toggle = (id: string) => setSel(s => {
    const n = { ...s };
    if (id in n) delete n[id]; else n[id] = '';
    return n;
  });
  const pick = (id: string, version: string) => setSel(s => ({ ...s, [id]: version }));
  const selections = (): Selection[] => Object.entries(sel).map(([productId, v]) => ({ productId, version: v || null }));
  const run = async (fn: () => Promise<ServerView>, ok: string) => {
    setNote(null); setBusy(true);
    try { onChange(await fn()); setNote({ ok: true, text: ok }); }
    catch (x) { setNote({ ok: false, text: msg(x) }); }
    finally { setBusy(false); }
  };

  const remove = async () => {
    setNote(null); setBusy(true);
    try { await api.deleteServer(server.id); onDelete(server.id); /* o card some da lista */ }
    catch (x) { setNote({ ok: false, text: msg(x) }); setBusy(false); setConfirmDel(false); }
  };

  const addrChanged = ip !== server.ip || Number(port) !== server.port;
  return (
    <article className="card server-card">
      <header className="cart-group-head">
        <div className="card-head">
          <span className="cart-thumb"><i className="fa-solid fa-server" aria-hidden="true" /></span>
          <div><h3>{server.label || 'Servidor'}</h3><code className="mono muted">{server.ip}:{server.port}</code></div>
        </div>
        {!server.active ? <span className="status EXPIRED">Suspenso</span> : server.lastSeenAt ? <span className="status PAID">Conectado</span> : <span className="status PENDING">Aguardando conexão</span>}
      </header>
      <p className="muted small-note">{server.lastSeenAt ? 'Última conexão: ' + new Date(server.lastSeenAt).toLocaleString('pt-BR') : 'Ainda não conectou.'}</p>

      <div className="checks" role="group" aria-label="Plugins deste servidor">
        {library.length === 0 && <p className="muted">Compre um plugin para poder marcá-lo aqui.</p>}
        {library.map(p => (
          <div className="pick server-plugin-pick" key={p.id}>
            <label className="server-plugin-choice">
              <input type="checkbox" checked={p.id in sel} onChange={() => toggle(p.id)} />
              <span className="server-plugin-thumb">
                <ServerPluginThumb productId={p.id} category={p.category} images={p.images?.length ? p.images : catalogImages[p.id] || []} />
              </span>
              <span className="server-plugin-copy">
                <b>{p.name}</b>
                <small>{p.category || 'Sem categoria'}</small>
              </span>
            </label>
            {p.id in sel && (
              <select aria-label={'Versão de ' + p.name} value={sel[p.id]} onChange={e => pick(p.id, e.target.value)}>
                <option value="">Sempre a mais recente ({p.version})</option>
                {p.versions.map(v => <option key={v.version} value={v.version}>{v.version}</option>)}
              </select>
            )}
          </div>
        ))}
      </div>
      <div className="row">
        <button className="btn primary" disabled={busy} onClick={() => run(() => api.setProducts(server.id, selections()), 'Atualizado! Ligar/desligar plugins vale em até 30 min. Para aplicar já (inclusive troca de versão), rode /coreplugins reload no servidor.')}>Atualizar</button>
      </div>

      <details>
        <summary>Trocar IP / porta</summary>
        <div className="row" style={{ marginTop: 10 }}>
          <input type="text" aria-label="IP" value={ip} onChange={e => setIp(e.target.value)} style={{ flex: '2 1 160px' }} />
          <input type="number" aria-label="Porta" min={1} max={65535} value={port} onChange={e => setPort(e.target.value)} style={{ flex: '1 1 90px' }} />
          <button className="btn" disabled={busy || !addrChanged} onClick={() => run(() => api.changeAddress(server.id, ip, Number(port)), 'Endereço alterado.')}>Salvar</button>
        </div>
      </details>
      {note && <p className={'notice' + (note.ok ? '' : ' bad')} role={note.ok ? 'status' : 'alert'}>{note.text}</p>}

      <div className="server-delete">
        {!confirmDel ? (
          <button type="button" className="link-danger" disabled={busy} onClick={() => setConfirmDel(true)}><i className="fa-solid fa-trash" aria-hidden="true" /> Excluir servidor</button>
        ) : (
          <div className="notice bad" role="alertdialog" aria-label="Confirmar exclusão do servidor">
            <p>Excluir <b>{server.label || server.ip + ':' + server.port}</b>? Os plugins marcados nele deixam de funcionar neste IP:porta e não dá para desfazer.</p>
            <div className="row">
              <button type="button" className="btn danger" disabled={busy} onClick={remove}>{busy ? 'Excluindo…' : 'Sim, excluir'}</button>
              <button type="button" className="btn" disabled={busy} onClick={() => setConfirmDel(false)}>Cancelar</button>
            </div>
          </div>
        )}
      </div>
    </article>
  );
}
