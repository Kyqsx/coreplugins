import { useCallback, useEffect, useRef, useState } from 'react';
import { api, REVIEW_MAX_COMMENT } from '../api';
import type { MyReviewState, ReviewsView, Session } from '../api';
import { dateBR, msg } from '../lib/format';

/** Estrelas só para exibir (nota inteira; a média é arredondada para a estrela mais próxima). */
export function Stars({ value, size }: { value: number; size?: 'lg' }) {
  const full = Math.max(0, Math.min(5, Math.round(value)));
  return (
    <span className={'stars' + (size === 'lg' ? ' lg' : '')} role="img" aria-label={full + ' de 5 estrelas'}>
      {[1, 2, 3, 4, 5].map(n => <i key={n} className={'fa-solid fa-star ' + (n <= full ? 'on' : 'off')} aria-hidden="true" />)}
    </span>
  );
}

const LABELS = ['', 'Ruim', 'Fraco', 'Bom', 'Muito bom', 'Excelente'];

/** Escolha de 1 a 5 estrelas, acessível (radiogroup, setas do teclado). */
function StarInput({ value, onChange, disabled }: { value: number; onChange: (n: number) => void; disabled?: boolean }) {
  const [hover, setHover] = useState(0);
  const shown = hover || value;
  const key = (e: React.KeyboardEvent) => {
    if (disabled) return;
    if (e.key === 'ArrowRight' || e.key === 'ArrowUp') { e.preventDefault(); onChange(Math.min(5, (value || 0) + 1)); }
    if (e.key === 'ArrowLeft' || e.key === 'ArrowDown') { e.preventDefault(); onChange(Math.max(1, (value || 2) - 1)); }
  };
  return (
    <div className="star-input">
      <div className="stars lg pick-stars" role="radiogroup" aria-label="Sua nota" onMouseLeave={() => setHover(0)} onKeyDown={key}>
        {[1, 2, 3, 4, 5].map(n => (
          <button key={n} type="button" role="radio" aria-checked={value === n} aria-label={n + (n === 1 ? ' estrela' : ' estrelas') + ' — ' + LABELS[n]}
            tabIndex={value === n || (!value && n === 1) ? 0 : -1} disabled={disabled}
            className={n <= shown ? 'on' : 'off'} onMouseEnter={() => setHover(n)} onFocus={() => setHover(0)} onClick={() => onChange(n)}>
            <i className="fa-solid fa-star" aria-hidden="true" />
          </button>
        ))}
      </div>
      <span className="muted star-label" aria-live="polite">{shown ? LABELS[shown] : 'Toque nas estrelas'}</span>
    </div>
  );
}

function Summary({ data }: { data: ReviewsView }) {
  const max = Math.max(1, ...data.distribution);
  return (
    <div className="review-summary">
      <div className="review-score">
        <b>{data.count === 0 ? '—' : data.average.toFixed(1).replace('.', ',')}</b>
        <Stars value={data.average} size="lg" />
        <span className="muted">{data.count} {data.count === 1 ? 'avaliação' : 'avaliações'}</span>
      </div>
      <ul className="review-bars" aria-label="Distribuição das notas">
        {[5, 4, 3, 2, 1].map(n => (
          <li key={n}>
            <span>{n} <i className="fa-solid fa-star" aria-hidden="true" /></span>
            <span className="review-bar" aria-hidden="true"><span style={{ width: (data.distribution[n - 1] / max) * 100 + '%' }} /></span>
            <span className="muted">{data.distribution[n - 1]}</span>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** Formulário do cliente que comprou: publica na hora, e depois ele pode editar ou apagar a própria avaliação. */
function ReviewForm({ productId, mine, onChanged }: { productId: string; mine: MyReviewState; onChanged: () => void }) {
  const cur = mine.review;
  const [rating, setRating] = useState(cur?.rating ?? 0);
  const [comment, setComment] = useState(cur?.comment ?? '');
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState('');
  const [ok, setOk] = useState('');
  const seen = useRef(cur?.updatedAt);

  // Se a avaliação mudou por fora (outra aba, recarregou), o formulário acompanha.
  useEffect(() => {
    if (seen.current !== cur?.updatedAt) { seen.current = cur?.updatedAt; setRating(cur?.rating ?? 0); setComment(cur?.comment ?? ''); }
  }, [cur]);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (rating < 1) { setErr('Escolha de 1 a 5 estrelas.'); return; }
    setErr(''); setOk(''); setBusy(true);
    try {
      await api.saveReview(productId, rating, comment);
      setOk(cur ? 'Avaliação atualizada.' : 'Avaliação publicada! Obrigado.');
      onChanged();
    } catch (x) { setErr(msg(x)); }
    finally { setBusy(false); }
  };
  const remove = async () => {
    if (!window.confirm('Apagar sua avaliação? Você poderá avaliar de novo depois.')) return;
    setErr(''); setOk(''); setBusy(true);
    try { await api.deleteReview(productId); setRating(0); setComment(''); onChanged(); }
    catch (x) { setErr(msg(x)); }
    finally { setBusy(false); }
  };

  return (
    <form className="side-box review-form" onSubmit={submit} aria-label={cur ? 'Editar sua avaliação' : 'Avaliar este plugin'}>
      <h3>{cur ? 'Sua avaliação' : 'Avalie este plugin'}</h3>
      {cur?.hidden && <p className="notice warn" role="status">Sua avaliação foi ocultada pela equipe e não aparece para outros clientes.</p>}
      <StarInput value={rating} onChange={setRating} disabled={busy} />
      <label className="f">Comentário <span className="muted">(opcional)</span>
        <textarea value={comment} onChange={e => setComment(e.target.value)} maxLength={REVIEW_MAX_COMMENT} placeholder="O que você achou? Conte como o plugin funcionou no seu servidor." />
        <small className="muted">{comment.length}/{REVIEW_MAX_COMMENT}</small>
      </label>
      {cur?.adminReply && <div className="review-reply"><b><i className="fa-solid fa-reply" aria-hidden="true" /> Resposta da equipe</b><p>{cur.adminReply}</p></div>}
      {err && <p className="notice bad" role="alert">{err}</p>}
      {ok && <p className="notice" role="status">{ok}</p>}
      <div className="row">
        <button className="btn primary" disabled={busy || rating < 1}>{busy ? 'Salvando…' : cur ? 'Salvar alterações' : 'Publicar avaliação'}</button>
        {cur && <button type="button" className="btn" onClick={remove} disabled={busy}>Apagar</button>}
      </div>
    </form>
  );
}

/** Avaliações na página do plugin: lista pública + formulário para quem comprou. */
export function Reviews({ productId, productName, session, openAuth }: { productId: string; productName: string; session: Session | null; openAuth: (m: 'login' | 'register') => void }) {
  const [data, setData] = useState<ReviewsView | null>(null);
  const [mine, setMine] = useState<MyReviewState | null>(null);
  const [err, setErr] = useState('');

  const load = useCallback(() => {
    api.reviews(productId).then(d => { setData(d); setErr(''); }).catch(e => setErr(msg(e)));
    if (session) api.myReview(productId).then(setMine).catch(() => setMine(null));
    else setMine(null);
  }, [productId, session]);
  useEffect(() => { setData(null); load(); }, [load]);

  return (
    <section className="card reviews" aria-labelledby="reviews-title">
      <h2 id="reviews-title">Avaliações</h2>
      {err && <p className="notice bad" role="alert">{err}</p>}
      {!data && !err && <p className="muted">Carregando avaliações…</p>}
      {data && (
        <div className="reviews-layout">
          <div className="reviews-side">
            <Summary data={data} />
            {!session && (
              <p className="notice">Só quem comprou {productName} pode avaliar. <button type="button" className="linklike" onClick={() => openAuth('login')}>Entre na sua conta</button> para avaliar.</p>
            )}
            {session && mine && (mine.canReview || mine.review) && <ReviewForm productId={productId} mine={mine} onChanged={load} />}
            {session && mine && !mine.canReview && !mine.review && (
              <p className="notice">Compre {productName} para poder avaliar.</p>
            )}
          </div>
          <div className="reviews-list">
            {data.items.length === 0 && <p className="muted">Ainda não há avaliações. Seja o primeiro a avaliar!</p>}
            {data.items.map(r => (
              <article key={r.id} className="review">
                <header>
                  <Stars value={r.rating} />
                  <b>{r.authorName}</b>
                  <time className="muted" dateTime={r.createdAt}>{dateBR(r.createdAt)}</time>
                  {Date.parse(r.updatedAt) - Date.parse(r.createdAt) > 1000 && <span className="muted">(editada)</span>}
                </header>
                {r.comment && <p className="review-text">{r.comment}</p>}
                {r.adminReply && (
                  <div className="review-reply">
                    <b><i className="fa-solid fa-reply" aria-hidden="true" /> Resposta da equipe{r.adminReplyAt ? ' · ' + dateBR(r.adminReplyAt) : ''}</b>
                    <p>{r.adminReply}</p>
                  </div>
                )}
              </article>
            ))}
          </div>
        </div>
      )}
    </section>
  );
}
