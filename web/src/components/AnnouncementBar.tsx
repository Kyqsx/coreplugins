import { useEffect, useState } from 'react';
import { api } from '../api';
import type { Announcement, AnnouncementKind } from '../api';

const KIND: Record<AnnouncementKind, { icon: string; label: string }> = {
  COUPON: { icon: 'fa-ticket', label: 'Cupom' },
  SOON: { icon: 'fa-hourglass-half', label: 'Em breve' },
  LAUNCH: { icon: 'fa-rocket', label: 'Novo' },
  NOTICE: { icon: 'fa-bullhorn', label: 'Aviso' },
};
const DISMISS_KEY = 'coreplugins.ann.dismissed';
const ROTATE_MS = 7000;

const readDismissed = (): number[] => {
  try { return JSON.parse(sessionStorage.getItem(DISMISS_KEY) || '[]') as number[]; } catch { return []; }
};
/** Só segue links internos (#/...) ou https; qualquer outra coisa vira texto sem link. */
const safeHref = (u: string | null) => (u && (/^#\//.test(u) || /^https:\/\//i.test(u)) ? u : null);

/** Faixa de anúncios (cupom, plugin em breve, lançamento, aviso) logo abaixo do cabeçalho. Cadastrada no painel admin. */
export function AnnouncementBar() {
  const [items, setItems] = useState<Announcement[]>([]);
  const [dismissed, setDismissed] = useState<number[]>(readDismissed);
  const [idx, setIdx] = useState(0);
  const [copied, setCopied] = useState(false);
  const [paused, setPaused] = useState(false);

  useEffect(() => {
    let alive = true;
    api.announcements().then(a => { if (alive) setItems(a); }).catch(() => { /* sem anúncio: a faixa simplesmente não aparece */ });
    return () => { alive = false; };
  }, []);

  const visible = items.filter(a => !dismissed.includes(a.id));
  const n = visible.length;
  useEffect(() => { if (idx >= n) setIdx(0); }, [n, idx]);
  useEffect(() => {
    if (n < 2 || paused) return;
    const t = setInterval(() => setIdx(i => (i + 1) % n), ROTATE_MS);
    return () => clearInterval(t);
  }, [n, paused]);
  useEffect(() => { setCopied(false); }, [idx]);

  if (n === 0) return null;
  const a = visible[Math.min(idx, n - 1)];
  const k = KIND[a.kind] ?? KIND.NOTICE;
  const href = safeHref(a.linkUrl);
  const external = href !== null && !href.startsWith('#');

  const close = () => {
    const next = [...dismissed, a.id];
    setDismissed(next);
    try { sessionStorage.setItem(DISMISS_KEY, JSON.stringify(next)); } catch { /* sem storage */ }
  };
  const copy = async () => {
    if (!a.couponCode) return;
    try { await navigator.clipboard.writeText(a.couponCode); setCopied(true); setTimeout(() => setCopied(false), 2000); } catch { /* sem permissão: o código fica visível para copiar à mão */ }
  };

  return (
    <div className={'ann-bar ann-' + a.kind.toLowerCase()} role="region" aria-label="Anúncios" onMouseEnter={() => setPaused(true)} onMouseLeave={() => setPaused(false)} onFocus={() => setPaused(true)} onBlur={() => setPaused(false)}>
      <div className="ann-inner">
        <span className="ann-tag"><i className={'fa-solid ' + k.icon} aria-hidden="true" /> {k.label}</span>
        <span className="ann-msg" key={a.id} aria-live="polite">{a.message}</span>
        {a.couponCode && (
          <button type="button" className="ann-code" onClick={copy} title="Copiar o código do cupom" aria-label={'Copiar o cupom ' + a.couponCode}>
            <code>{a.couponCode}</code>
            <i className={'fa-solid ' + (copied ? 'fa-check' : 'fa-copy')} aria-hidden="true" />
            <span className="ann-copied" role="status">{copied ? 'Copiado!' : ''}</span>
          </button>
        )}
        {href && <a className="ann-link" href={href} {...(external ? { target: '_blank', rel: 'noopener noreferrer' } : {})}>{a.linkLabel || 'Ver'} <i className="fa-solid fa-arrow-right" aria-hidden="true" /></a>}
        {n > 1 && (
          <span className="ann-dots" role="group" aria-label="Escolher anúncio">
            {visible.map((v, i) => <button type="button" key={v.id} className={i === idx ? 'on' : undefined} aria-label={'Anúncio ' + (i + 1) + ' de ' + n} aria-current={i === idx} onClick={() => setIdx(i)} />)}
          </span>
        )}
        <button type="button" className="ann-close" onClick={close} aria-label="Fechar este anúncio"><i className="fa-solid fa-xmark" aria-hidden="true" /></button>
      </div>
    </div>
  );
}
