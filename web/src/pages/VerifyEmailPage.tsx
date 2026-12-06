import { useEffect, useRef, useState } from 'react';
import { api } from '../api';
import { go } from '../router';
import { msg } from '../lib/format';
import { ModalBackdrop, useModalBehavior } from '../components/Modal';

/** Modal aberto pelo link do e-mail de confirmação do cadastro (#/confirmar-email/<token>). */
export function VerifyEmailPage({ token, openAuth }: { token: string; openAuth: (m: 'login' | 'register') => void }) {
  const [state, setState] = useState<'loading' | 'ok' | 'error'>('loading');
  const [err, setErr] = useState('');
  const started = useRef(false); // StrictMode roda o efeito duas vezes; o token é de uso único
  const close = () => go('#/');
  useModalBehavior(close);

  useEffect(() => {
    if (started.current) return;
    started.current = true;
    api.verifyEmail(token)
      .then(() => setState('ok'))
      .catch(x => { setErr(msg(x)); setState('error'); });
  }, [token]);

  return (
    <ModalBackdrop onClose={close}>
      <div className={`modal verify-modal verify-${state}`} role="dialog" aria-modal="true" aria-labelledby="verify-title">
        <img className="deco deco-br" src="/art/island-big.svg" alt="" aria-hidden="true" />
        {state === 'loading' ? (
          <>
            <div className="modal-head">
              <h2 id="verify-title">Confirmando seu e-mail…</h2>
              <button type="button" className="icon-btn" onClick={close} aria-label="Fechar"><i className="fa-solid fa-xmark" aria-hidden="true" /></button>
            </div>
            <div className="modal-body verify-status">
              <i className="fa-solid fa-circle-notch verify-status-icon" aria-hidden="true" />
              <p className="muted">Só um instante.</p>
            </div>
          </>
        ) : state === 'ok' ? (
          <>
            <div className="modal-head">
              <h2 id="verify-title"><i className="fa-solid fa-circle-check" aria-hidden="true" /> E-mail confirmado!</h2>
              <button type="button" className="icon-btn" onClick={close} aria-label="Fechar" autoFocus><i className="fa-solid fa-xmark" aria-hidden="true" /></button>
            </div>
            <div className="modal-body">
              <p>Sua conta está ativa. Agora é só entrar com o e-mail e a senha que você cadastrou.</p>
            </div>
            <div className="modal-foot">
              <button type="button" className="btn primary" onClick={() => { close(); openAuth('login'); }}>Entrar</button>
              <button type="button" className="link-continue" onClick={close}>Continuar na loja</button>
            </div>
          </>
        ) : (
          <>
            <div className="modal-head">
              <h2 id="verify-title"><i className="fa-solid fa-triangle-exclamation" aria-hidden="true" /> Não foi possível confirmar</h2>
              <button type="button" className="icon-btn" onClick={close} aria-label="Fechar" autoFocus><i className="fa-solid fa-xmark" aria-hidden="true" /></button>
            </div>
            <div className="modal-body">
              <p className="notice bad" role="alert">{err}</p>
              <p className="muted">Tente entrar: se o e-mail ainda não estiver confirmado, você pode pedir um novo link na tela de login.</p>
            </div>
            <div className="modal-foot">
              <button type="button" className="btn primary" onClick={() => { close(); openAuth('login'); }}>Ir para o login</button>
              <button type="button" className="link-continue" onClick={close}>Fechar</button>
            </div>
          </>
        )}
      </div>
    </ModalBackdrop>
  );
}
