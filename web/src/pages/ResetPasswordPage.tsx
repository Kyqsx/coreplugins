import { useState } from 'react';
import { api } from '../api';
import type { Session } from '../api';
import { go } from '../router';
import { msg } from '../lib/format';

/** Página aberta pelo link do e-mail de "esqueci minha senha" (#/reset-senha/<token>). */
export function ResetPasswordPage({ token, onDone }: { token: string; onDone: (s: Session) => void }) {
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [err, setErr] = useState('');
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(false);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErr('');
    if (password !== confirm) { setErr('As senhas não são iguais.'); return; }
    setBusy(true);
    try {
      const session = await api.resetPassword(token, password);
      setDone(true);
      onDone(session);
      setTimeout(() => go('#/area'), 1500);
    } catch (x) { setErr(msg(x)); setBusy(false); }
  };

  if (done) {
    return (
      <div className="stack">
        <h2>Senha redefinida!</h2>
        <p className="muted">Já entramos na sua conta. Te levando para a Área do Cliente…</p>
      </div>
    );
  }

  return (
    <div className="stack">
      <h2>Criar uma nova senha</h2>
      <form onSubmit={submit} style={{ maxWidth: 360 }}>
        <label className="f">Nova senha <span className="muted">(mínimo 8 caracteres)</span>
          <input type="password" value={password} onChange={e => setPassword(e.target.value)} autoComplete="new-password" minLength={8} autoFocus required />
        </label>
        <label className="f">Confirmar nova senha
          <input type="password" value={confirm} onChange={e => setConfirm(e.target.value)} autoComplete="new-password" minLength={8} required />
        </label>
        {err && <p className="notice bad" role="alert">{err}</p>}
        <button className="btn primary" disabled={busy} style={{ marginTop: 8 }}>{busy ? 'Aguarde…' : 'Salvar nova senha'}</button>
      </form>
      {err && <p className="muted">Link inválido ou expirado? <a href="#/" onClick={e => { e.preventDefault(); go('#/'); }}>Volte e peça um novo</a> na tela de login.</p>}
    </div>
  );
}
