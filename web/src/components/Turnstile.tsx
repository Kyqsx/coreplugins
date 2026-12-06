import { useEffect, useRef, useState } from 'react';
import type { ReactNode } from 'react';

// Cloudflare Turnstile (CAPTCHA). O widget só aparece DEPOIS de falhas de login: o servidor responde com
// code === 'captcha_required' e o formulário chama require().

interface TurnstileApi {
  render: (el: HTMLElement, options: Record<string, unknown>) => string;
  remove: (id: string) => void;
}
declare global { interface Window { turnstile?: TurnstileApi } }

const SRC = 'https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit';
let loading: Promise<TurnstileApi> | null = null;

function loadScript(): Promise<TurnstileApi> {
  if (window.turnstile) return Promise.resolve(window.turnstile);
  if (!loading) {
    loading = new Promise<TurnstileApi>((resolve, reject) => {
      const s = document.createElement('script');
      s.src = SRC; s.async = true; s.defer = true;
      s.onload = () => (window.turnstile ? resolve(window.turnstile) : reject(new Error('turnstile')));
      s.onerror = () => { loading = null; reject(new Error('turnstile')); };
      document.head.appendChild(s);
    });
  }
  return loading;
}

export function Turnstile({ siteKey, onToken, onError }: { siteKey: string; onToken: (token: string) => void; onError?: () => void }) {
  const box = useRef<HTMLDivElement>(null);
  const cb = useRef({ onToken, onError });
  cb.current = { onToken, onError };

  useEffect(() => {
    let widget: string | null = null;
    let dead = false;
    loadScript().then(t => {
      if (dead || !box.current) return;
      widget = t.render(box.current, {
        sitekey: siteKey,
        theme: 'light',
        callback: (token: string) => cb.current.onToken(token),
        'expired-callback': () => cb.current.onToken(''),
        'error-callback': () => { cb.current.onToken(''); cb.current.onError?.(); },
      });
    }).catch(() => { if (!dead) cb.current.onError?.(); });
    return () => { dead = true; if (widget && window.turnstile) window.turnstile.remove(widget); };
  }, [siteKey]);

  return <div ref={box} style={{ minHeight: 65, display: 'flex', justifyContent: 'center' }} />;
}

export interface CaptchaConfig { enabled: boolean; siteKey?: string }

/**
 * Estado do CAPTCHA de um formulário de login. `require()`: o servidor pediu (mostra o widget e busca a chave
 * pública na primeira vez). `refresh()`: o token vale uma vez só, então depois de cada tentativa pede outro.
 * `token` vai no corpo do login só quando `needed`.
 */
export function useCaptcha(fetchConfig: () => Promise<CaptchaConfig>) {
  const [needed, setNeeded] = useState(false);
  const [siteKey, setSiteKey] = useState('');
  const [token, setToken] = useState('');
  const [round, setRound] = useState(0);
  const [failed, setFailed] = useState(false);

  const refresh = () => { setToken(''); setRound(r => r + 1); };
  const require = async () => {
    setNeeded(true); refresh();
    if (siteKey) return;
    try {
      const c = await fetchConfig();
      if (c.enabled && c.siteKey) setSiteKey(c.siteKey); else setFailed(true);
    } catch { setFailed(true); }
  };

  const widget: ReactNode = needed ? (
    <div className="stack">
      <p className="muted">Confirme que você não é um robô para tentar de novo.</p>
      {siteKey && <Turnstile key={round} siteKey={siteKey} onToken={setToken} onError={() => setFailed(true)} />}
      {failed && <p className="notice bad" role="alert">Não foi possível carregar a verificação. Recarregue a página e tente de novo.</p>}
    </div>
  ) : null;

  return { needed, token, widget, require, refresh };
}
