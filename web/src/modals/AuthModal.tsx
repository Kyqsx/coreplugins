import { useEffect, useState } from 'react';
import { api } from '../api';
import type { Session } from '../api';
import { ModalBackdrop, useModalBehavior } from '../components/Modal';
import { msg } from '../lib/format';

// ---------- conta ----------
export function AuthModal({ mode, setMode, onClose, onDone }: { mode: 'login' | 'register'; setMode: (m: 'login' | 'register') => void; onClose: () => void; onDone: (s: Session) => void }) {
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [err, setErr] = useState('');
  const [busy, setBusy] = useState(false);
  const reg = mode === 'register';

  useModalBehavior(onClose);
  useEffect(() => { setErr(''); }, [mode]);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErr(''); setBusy(true);
    try { onDone(reg ? await api.register(name, email, password) : await api.login(email, password)); }
    catch (x) { setErr(msg(x)); setBusy(false); }
  };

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
            {err && <p className="notice bad" role="alert">{err}</p>}
          </div>
          <div className="modal-foot">
            <button className="btn primary" disabled={busy}>{busy ? 'Aguarde…' : reg ? 'Criar conta' : 'Entrar'}</button>
            <p className="muted" style={{ textAlign: 'center' }}>{reg
              ? <>Já tem conta? <a href="#/entrar" onClick={e => { e.preventDefault(); setMode('login'); }}>Entrar</a></>
              : <>Primeira vez? <a href="#/cadastro" onClick={e => { e.preventDefault(); setMode('register'); }}>Criar conta</a></>}</p>
          </div>
        </form>
      </div>
    </ModalBackdrop>
  );
}
