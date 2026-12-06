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
      <div className="servers-layout">
        <div className="cart-bar">
          <span className="muted">Informe o IP e a porta exatos do servidor (a porta do <code>server.properties</code>). A licença vale para esse IP:porta.</span>
        </div>
        <aside className="cart-side" aria-label="Adicionar servidor">
          <AddServer onAdded={onAdded} />
        </aside>
        <div className="cart-main">
          {ready && servers.length === 0 && <EmptyBox icon="fa-server" text="Nenhum servidor cadastrado ainda. Adicione o primeiro acima." />}
          {servers.map(s => <ServerCard key={s.id} server={s} library={library} catalogImages={catalogImages} onChange={replace} onDelete={onDeleted} />)}
        </div>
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
    <form className="side-box server-add-form" onSubmit={submit} aria-label="Adicionar servidor">
      <h3><i className="fa-solid fa-plus" aria-hidden="true" /> Adicionar servidor</h3>
      <label className="f"><span>IP</span><input type="text" value={ip} onChange={e => setIp(e.target.value)} placeholder="127.0.0.1" required /></label>
      <label className="f"><span>Porta</span><input type="number" min={1} max={65535} value={port} onChange={e => setPort(e.target.value)} required /></label>
      <label className="f"><span>Apelido</span><input type="text" value={lbl} onChange={e => setLbl(e.target.value)} maxLength={60} /></label>
      {err && <p className="notice bad server-add-error" role="alert">{err}</p>}
      <button className="btn primary server-add-submit" disabled={busy}>{busy ? 'Adicionando…' : 'Adicionar'}</button>
    </form>
  );
}

/** productId -> versão escolhida ('' = acompanhar a mais recente). Só os plugins marcados têm entrada. */
export type Picks = Record<string, string>;

export const picksOf = (s: ServerView): Picks => Object.fromEntries(s.products.map(p => [p.productId, p.version ?? '']));

export function ServerCard({ server, library, catalogImages, onChange, onDelete }: { server: ServerView; library: LibraryItem[]; catalogImages: Record<string, number[]>; onChange: (s: ServerView) => void; onDelete: (id: number) => void }) {
  const [confirmDel, setConfirmDel] = useState(false);
  const [tab, setTab] = useState<'server' | 'plugins'>('server');
  const [sel, setSel] = useState<Picks>(picksOf(server));
  const [ip, setIp] = useState(server.ip);
  const [port, setPort] = useState(String(server.port));
  const [label, setLabel] = useState(server.label || '');
  const [note, setNote] = useState<{ ok: boolean; text: string } | null>(null);
  const [busy, setBusy] = useState(false);

  useEffect(() => { setSel(picksOf(server)); setIp(server.ip); setPort(String(server.port)); setLabel(server.label || ''); }, [server]);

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

  const addrChanged = ip !== server.ip || Number(port) !== server.port || label !== (server.label || '');
  return (
    <details className="card server-card server-list-item">
      <summary className="server-summary" aria-label={'Gerenciar servidor ' + (server.label || server.ip)}>
        <span className="server-summary-main">
          <span className="cart-thumb"><i className="fa-solid fa-server" aria-hidden="true" /></span>
          <span className="server-summary-name">
            <b>{server.label || 'Servidor'}</b>
            <code className="mono muted">{server.ip}:{server.port}</code>
          </span>
        </span>
        <span className="server-summary-meta">
          <span className="server-plugin-count"><i className="fa-solid fa-puzzle-piece" aria-hidden="true" /> {server.products.length} {server.products.length === 1 ? 'plugin ativo' : 'plugins ativos'}</span>
          <span className={'status ' + (server.active ? 'PAID' : 'EXPIRED')}>{server.active ? 'Licença ativa' : 'Licença suspensa'}</span>
        </span>
        <span className="btn primary server-manage">Gerenciar <i className="fa-solid fa-chevron-down" aria-hidden="true" /></span>
      </summary>

      <div className="server-management">
        <p className="muted small-note">
          {server.lastSeenAt
            ? 'Última conexão: ' + new Date(server.lastSeenAt).toLocaleString('pt-BR')
            : 'Ainda não conectou.'}
        </p>

        <div className="server-tabs" role="tablist" aria-label={'Configurações de ' + (server.label || server.ip)}>
          <button type="button" role="tab" aria-selected={tab === 'server'} className={tab === 'server' ? 'on' : ''} onClick={() => setTab('server')}>
            <i className="fa-solid fa-server" aria-hidden="true" /> Dados do servidor
          </button>
          <button type="button" role="tab" aria-selected={tab === 'plugins'} className={tab === 'plugins' ? 'on' : ''} onClick={() => setTab('plugins')}>
            <i className="fa-solid fa-puzzle-piece" aria-hidden="true" /> Plugins
          </button>
        </div>

        {tab === 'server' ? (
          <div className="server-data-tab" role="tabpanel">
            <div className="server-fields">
              <label className="f">Nome / apelido
                <input type="text" value={label} onChange={e => setLabel(e.target.value)} maxLength={60} placeholder="Servidor" />
              </label>
              <label className="f">IP
                <input type="text" aria-label="IP" value={ip} onChange={e => setIp(e.target.value)} />
              </label>
              <label className="f">Porta
                <input type="number" aria-label="Porta" min={1} max={65535} value={port} onChange={e => setPort(e.target.value)} />
              </label>
            </div>
            <div className="row">
              <button className="btn primary" disabled={busy || !addrChanged} onClick={() => run(() => api.changeAddress(server.id, ip, Number(port), label), 'Dados do servidor atualizados.')}>Salvar dados</button>
            </div>
          </div>
        ) : (
          <div role="tabpanel">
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
            <div className="row" style={{ marginTop: 12 }}>
              <button className="btn primary" disabled={busy} onClick={() => run(() => api.setProducts(server.id, selections()), 'Atualizado! Ligar/desligar plugins vale em até 30 min. Para aplicar já (inclusive troca de versão), rode /coreplugins reload no servidor.')}>Atualizar plugins</button>
            </div>
          </div>
        )}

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
      </div>
    </details>
  );
}
