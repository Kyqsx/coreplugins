import { useEffect, useState } from 'react';
import { api, ApiError } from '../api';
import type { Session } from '../api';
import { ModalBackdrop, useModalBehavior } from '../components/Modal';
import { useCaptcha } from '../components/Turnstile';
import { msg } from '../lib/format';

// ---------- conta ----------
export function AuthModal({ mode, setMode, onClose, onDone }: { mode: 'login' | 'register'; setMode: (m: 'login' | 'register') => void; onClose: () => void; onDone: (s: Session) => void }) {
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [err, setErr] = useState('');
  const [busy, setBusy] = useState(false);
  const reg = mode === 'register';
  const cap = useCaptcha(api.captchaConfig); // só aparece depois de falhas de login

  // "Esqueci minha senha": sub-tela dentro do próprio modal de login, não muda o `mode`.
  const [forgot, setForgot] = useState(false);
  const [forgotSent, setForgotSent] = useState(false);

  // Confirmação de e-mail: `pending` = cadastro feito, falta clicar no link; `unverified` = login/cadastro recusado por isso.
  const [pending, setPending] = useState(false);
  const [unverified, setUnverified] = useState(false);
  const [resent, setResent] = useState(false);

  useModalBehavior(onClose);
  useEffect(() => { setErr(''); setForgot(false); setForgotSent(false); setPending(false); setUnverified(false); setResent(false); }, [mode]);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErr(''); setBusy(true);
    setUnverified(false); setResent(false);
    try {
      if (reg) { await api.register(name, email, password); setPending(true); setBusy(false); }
      else onDone(await api.login(email, password, cap.needed ? cap.token : undefined));
    }
    catch (x) {
      setErr(msg(x)); setBusy(false);
      if (x instanceof ApiError && x.code === 'email_not_verified') setUnverified(true);
      if (!reg) {
        if (x instanceof ApiError && x.code === 'captcha_required') void cap.require();
        else if (cap.needed) cap.refresh(); // o token valia uma vez só
      }
    }
  };

  const resend = async () => {
    setErr(''); setBusy(true);
    try { await api.resendVerification(email); setResent(true); setUnverified(false); }
    catch (x) { setErr(msg(x)); }
    finally { setBusy(false); }
  };

  const submitForgot = async (e: React.FormEvent) => {
    e.preventDefault();
    setErr(''); setBusy(true);
    try { await api.forgotPassword(email); setForgotSent(true); }
    catch (x) { setErr(msg(x)); }
    finally { setBusy(false); }
  };

  if (forgot) {
    return (
      <ModalBackdrop onClose={onClose}>
        <div className="modal" role="dialog" aria-modal="true" aria-labelledby="forgot-title">
          <div className="modal-head">
            <h2 id="forgot-title">Esqueci minha senha</h2>
            <button type="button" className="icon-btn" onClick={onClose} aria-label="Fechar"><i className="fa-solid fa-xmark" aria-hidden="true" /></button>
          </div>
          {forgotSent ? (
            <div className="modal-body">
              <p>Se <strong>{email}</strong> tiver uma conta, enviamos um link para redefinir a senha. Confira também a caixa de spam.</p>
            </div>
          ) : (
            <form onSubmit={submitForgot}>
              <div className="modal-body">
                <p className="muted">Informe o e-mail da sua conta — vamos mandar um link para você criar uma senha nova.</p>
                <label className="f">E-mail<input type="email" value={email} onChange={e => setEmail(e.target.value)} autoComplete="email" autoFocus required /></label>
                {err && <p className="notice bad" role="alert">{err}</p>}
              </div>
              <div className="modal-foot">
                <button className="btn primary" disabled={busy}>{busy ? 'Aguarde…' : 'Enviar link'}</button>
              </div>
            </form>
          )}
          <p className="muted" style={{ textAlign: 'center', padding: '0 20px 20px' }}>
            <a href="#/entrar" onClick={e => { e.preventDefault(); setForgot(false); }}>Voltar para o login</a>
          </p>
        </div>
      </ModalBackdrop>
    );
  }

  if (pending) {
    return (
      <ModalBackdrop onClose={onClose}>
        <div className="modal" role="dialog" aria-modal="true" aria-labelledby="verify-title">
          <div className="modal-head">
            <h2 id="verify-title">Confirme seu e-mail</h2>
            <button type="button" className="icon-btn" onClick={onClose} aria-label="Fechar"><i className="fa-solid fa-xmark" aria-hidden="true" /></button>
          </div>
          <div className="modal-body">
            <p>Enviamos um link de confirmação para <strong>{email}</strong>. Clique nele para ativar sua conta e depois entre com sua senha. Confira também a caixa de spam.</p>
            {resent && <p className="notice" role="status">Pronto! Se o e-mail ainda estiver pendente, mandamos um novo link.</p>}
            {err && <p className="notice bad" role="alert">{err}</p>}
          </div>
          <div className="modal-foot">
            <button type="button" className="btn" disabled={busy} onClick={resend}>{busy ? 'Aguarde…' : 'Reenviar e-mail'}</button>
            <p className="muted" style={{ textAlign: 'center' }}>
              <a href="#/entrar" onClick={e => { e.preventDefault(); setMode('login'); }}>Já confirmei, entrar</a>
            </p>
          </div>
        </div>
      </ModalBackdrop>
    );
  }

  return (
    <ModalBackdrop onClose={onClose}>
      <div className="modal" role="dialog" aria-modal="true" aria-labelledby="auth-title">
        {reg ? (
          <>
            <img className="deco deco-tl" src="/art/island-house.svg" alt="" aria-hidden="true" />
            <img className="deco deco-tr" src="/art/gem.svg" alt="" aria-hidden="true" />
            <img className="deco deco-br" src="/art/chest.svg" alt="" aria-hidden="true" />
          </>
        ) : (
          <>
            <img className="deco deco-tl" src="/art/island-mid.svg" alt="" aria-hidden="true" />
            <img className="deco deco-tr" src="/art/cloud.svg" alt="" aria-hidden="true" />
            <img className="deco deco-br" src="/art/torch.svg" alt="" aria-hidden="true" />
          </>
        )}
        <div className="modal-head">
          <h2 id="auth-title"> {reg ? 'Criar conta' : 'Entrar'}</h2>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Fechar"><i className="fa-solid fa-xmark" aria-hidden="true" /></button>
        </div>
        <form onSubmit={submit}>
          <div className="modal-body">
            {reg && <label className="f">Nome<input type="text" value={name} onChange={e => setName(e.target.value)} autoComplete="name" autoFocus required /></label>}
            <label className="f">E-mail<input type="email" value={email} onChange={e => setEmail(e.target.value)} autoComplete="email" autoFocus={!reg} required /></label>
            <label className="f">Senha{reg && <span className="muted"> (mínimo 8 caracteres)</span>}
              <input type="password" value={password} onChange={e => setPassword(e.target.value)} autoComplete={reg ? 'new-password' : 'current-password'} minLength={reg ? 8 : undefined} required />
            </label>
            {!reg && <p style={{ margin: '-8px 0 0', textAlign: 'right' }}><a href="#/esqueci-senha" onClick={e => { e.preventDefault(); setForgot(true); }}>Esqueci minha senha</a></p>}
            {!reg && cap.widget}
            {err && <p className="notice bad" role="alert">{err}</p>}
            {resent && <p className="notice" role="status">Pronto! Se o e-mail ainda estiver pendente, mandamos um novo link.</p>}
            {unverified && <p style={{ margin: 0 }}><button type="button" className="btn" disabled={busy} onClick={resend}>Reenviar e-mail de confirmação</button></p>}
          </div>
          <div className="modal-foot">
            <button className="btn primary" disabled={busy || (!reg && cap.needed && !cap.token)}>{busy ? 'Aguarde…' : reg ? 'Criar conta' : 'Entrar'}</button>
            <p className="muted" style={{ textAlign: 'center' }}>{reg
              ? <>Já tem conta? <a href="#/entrar" onClick={e => { e.preventDefault(); setMode('login'); }}>Entrar</a></>
              : <>Primeira vez? <a href="#/cadastro" onClick={e => { e.preventDefault(); setMode('register'); }}>Criar conta</a></>}</p>
          </div>
        </form>
      </div>
    </ModalBackdrop>
  );
}
