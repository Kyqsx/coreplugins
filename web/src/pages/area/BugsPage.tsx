import { useEffect, useRef, useState } from 'react';
import { api, BUG_LIMITS, BUG_PLATFORM, BUG_STATUS, downloadBugAttachment } from '../../api';
import type { BugAttachment, BugReport, LibraryItem } from '../../api';
import { EmptyBox, PageHead } from '../../components/PageParts';
import { fmtMB, msg } from '../../lib/format';

/** Reportar bug: formulário (com anexos) ao lado e, na lista, o andamento dos reports já enviados. */
export function BugsPage({ library }: { library: LibraryItem[] }) {
  const [bugs, setBugs] = useState<BugReport[]>([]);
  const [ready, setReady] = useState(false);
  const [err, setErr] = useState('');

  useEffect(() => {
    api.bugs().then(b => { setBugs(b); setErr(''); }).catch(e => setErr(msg(e))).finally(() => setReady(true));
  }, []);

  return (
    <div className="stack bug-page">
      <PageHead icon="fa-bug" kicker="Suporte" title="Reportar bug" />
      {err && <p className="notice bad" role="alert">{err}</p>}
      <div className="bug-intro">
        <span className="bug-intro-icon"><i className="fa-solid fa-lightbulb" aria-hidden="true" /></span>
        <p><b>Encontrou algo que não está funcionando?</b><span>Conte o que aconteceu, informe onde ocorreu e, se possível, anexe um print ou o <code>latest.log</code>. A equipe responderá por aqui.</span></p>
      </div>
      <div className="bug-layout">
        <section className="bug-history" aria-label="Histórico de reports">
          <header className="bug-section-head">
            <div><span className="kicker-sm">Acompanhamento</span><h2>Seus reports</h2></div>
            {ready && bugs.length > 0 && <span className="bug-count">{bugs.length} {bugs.length === 1 ? 'report' : 'reports'}</span>}
          </header>
          {!ready && <div className="bug-loading"><i className="fa-solid fa-hourglass-half" aria-hidden="true" /> Carregando seus reports…</div>}
          {ready && bugs.length === 0 && !err && <EmptyBox icon="fa-bug" text="Você ainda não enviou nenhum report." />}
          {bugs.map(b => <BugCard key={b.id} bug={b} />)}
        </section>
        <aside className="bug-compose" aria-label="Novo report">
          <BugForm library={library} onCreated={b => setBugs(prev => [b, ...prev])} />
        </aside>
      </div>
    </div>
  );
}

function BugCard({ bug }: { bug: BugReport }) {
  const [note, setNote] = useState('');
  const download = async (a: BugAttachment) => {
    setNote('');
    try { await downloadBugAttachment(bug.id, a); } catch (x) { setNote(msg(x)); }
  };
  return (
    <article className="card bug-card">
      <header className="bug-card-head">
        <div>
          <h3>{bug.title}</h3>
          <div className="bug-meta">
            <span>#{bug.id}</span>
            <time dateTime={bug.createdAt}>{new Date(bug.createdAt).toLocaleString('pt-BR')}</time>
            {bug.productName && <span><i className="fa-solid fa-puzzle-piece" aria-hidden="true" />{bug.productName}</span>}
            {bug.platform && <span><i className="fa-solid fa-server" aria-hidden="true" />{BUG_PLATFORM[bug.platform] ?? bug.platform}</span>}
          </div>
        </div>
        <span className={'status ' + bug.status}>{BUG_STATUS[bug.status]}</span>
      </header>
      <p className="bug-desc">{bug.description}</p>
      {bug.attachments.length > 0 && (
        <div className="bug-files" role="group" aria-label="Anexos">
          {bug.attachments.map(a => (
            <button key={a.id} type="button" className="btn small" onClick={() => download(a)} title={a.fileName}>
              <i className={'fa-solid ' + (a.contentType.startsWith('image/') ? 'fa-image' : 'fa-file-lines')} aria-hidden="true" /> {a.fileName} <span className="muted">({fmtMB(a.sizeBytes)})</span>
            </button>
          ))}
        </div>
      )}
      {bug.adminNote && <div className="bug-note"><b>Resposta da equipe</b><span className="bug-desc">{bug.adminNote}</span></div>}
      {note && <p className="notice bad" role="alert">{note}</p>}
    </article>
  );
}

function BugForm({ library, onCreated }: { library: LibraryItem[]; onCreated: (b: BugReport) => void }) {
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [productId, setProductId] = useState('');
  const [platform, setPlatform] = useState('');
  const [files, setFiles] = useState<File[]>([]);
  const [err, setErr] = useState('');
  const [ok, setOk] = useState('');
  const [busy, setBusy] = useState(false);
  const picker = useRef<HTMLInputElement>(null);

  const pick = (list: FileList | null) => {
    setErr('');
    const next = [...files, ...Array.from(list ?? [])];
    if (picker.current) picker.current.value = ''; // permite escolher o mesmo arquivo de novo depois de remover
    if (next.length > BUG_LIMITS.files) { setErr('Envie no máximo ' + BUG_LIMITS.files + ' anexos.'); return; }
    const big = next.find(f => f.size > BUG_LIMITS.fileBytes);
    if (big) { setErr('"' + big.name + '" passa de ' + fmtMB(BUG_LIMITS.fileBytes) + '.'); return; }
    if (next.reduce((n, f) => n + f.size, 0) > BUG_LIMITS.totalBytes) { setErr('Os anexos passam de ' + fmtMB(BUG_LIMITS.totalBytes) + ' no total.'); return; }
    setFiles(next);
  };

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErr(''); setOk(''); setBusy(true);
    try {
      const form = new FormData();
      form.append('title', title);
      form.append('description', description);
      if (productId) form.append('productId', productId);
      if (platform) form.append('platform', platform);
      files.forEach(f => form.append('files', f));
      onCreated(await api.createBug(form));
      setTitle(''); setDescription(''); setProductId(''); setPlatform(''); setFiles([]);
      setOk('Report enviado! Avisaremos por aqui quando houver resposta.');
    } catch (x) { setErr(msg(x)); }
    finally { setBusy(false); }
  };

  return (
    <form className="side-box bug-form" onSubmit={submit} aria-label="Novo report de bug">
      <div className="bug-form-title">
        <span className="bug-form-icon"><i className="fa-solid fa-pen-to-square" aria-hidden="true" /></span>
        <div><span className="kicker-sm">Suporte</span><h3>Novo report</h3></div>
      </div>
      <p className="muted bug-form-hint">Quanto mais detalhes, mais rápido conseguimos ajudar.</p>
      <label className="f">Título<input type="text" value={title} onChange={e => setTitle(e.target.value)} minLength={5} maxLength={120} placeholder="Ex.: /spawner não abre o menu" required /></label>
      <label className="f">Plugin <span className="muted">(opcional)</span>
        <select value={productId} onChange={e => setProductId(e.target.value)}>
          <option value="">Nenhum / não sei</option>
          {library.map(p => <option key={p.id} value={p.id}>{p.name}</option>)}
        </select>
      </label>
      <label className="f">Onde aconteceu <span className="muted">(opcional)</span>
        <select value={platform} onChange={e => setPlatform(e.target.value)}>
          <option value="">Não sei</option>
          {Object.entries(BUG_PLATFORM).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
        </select>
      </label>
      <label className="f">O que aconteceu?
        <textarea value={description} onChange={e => setDescription(e.target.value)} minLength={10} maxLength={4000} placeholder="O que você fez, o que esperava e o que aconteceu. Informe a versão do servidor e do plugin, se souber." required />
        <small className="muted">{description.length}/4000</small>
      </label>
      <div className="bug-attachments">
        <span className="bug-attachments-label">Anexos <small className="muted">Até {BUG_LIMITS.files} arquivos · {fmtMB(BUG_LIMITS.fileBytes)} cada</small></span>
        <input ref={picker} type="file" multiple accept={BUG_LIMITS.accept} onChange={e => pick(e.target.files)} aria-label="Escolher anexos" />
        {files.map((f, i) => (
          <div className="row between" key={f.name + i}>
            <span className="mono">{f.name} <span className="muted">({fmtMB(f.size)})</span></span>
            <button type="button" className="btn small" onClick={() => setFiles(files.filter((_, j) => j !== i))} aria-label={'Remover ' + f.name}>Remover</button>
          </div>
        ))}
        <small className="muted bug-privacy"><i className="fa-solid fa-shield-halved" aria-hidden="true" /> Logs podem conter dados pessoais. Confira antes de enviar; nunca anexe senhas ou tokens.</small>
      </div>
      {err && <p className="notice bad" role="alert">{err}</p>}
      {ok && <p className="notice" role="status">{ok}</p>}
      <button className="btn primary block" disabled={busy}>{busy ? 'Enviando…' : 'Enviar report'}</button>
    </form>
  );
}
