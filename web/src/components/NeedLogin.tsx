export function NeedLogin({ openAuth }: { openAuth: (m: 'login' | 'register') => void }) {
  return (
    <div className="stack">
      <h2>Entre na sua conta</h2>
      <p className="muted">Você precisa estar logado para ver esta página.</p>
      <div className="row"><button type="button" className="btn primary" onClick={() => openAuth('login')}>Entrar</button><button type="button" className="btn" onClick={() => openAuth('register')}>Criar conta</button></div>
    </div>
  );
}
