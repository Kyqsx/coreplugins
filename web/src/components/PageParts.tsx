/** Cabeçalho de página: ícone azul em bloco + kicker + título, como no topo do carrinho. */
export function PageHead({ icon, kicker, title, children }: { icon: string; kicker: string; title: string; children?: React.ReactNode }) {
  return (
    <header className="page-head">
      <div className="cart-headline">
        <span className="cart-headico"><i className={'fa-solid ' + icon} aria-hidden="true" /></span>
        <div><span className="kicker-sm">{kicker}</span><h2>{title}</h2></div>
      </div>
      {children}
    </header>
  );
}

/** Título de seção com linha tracejada, como os grupos do carrinho. */
export function SecHead({ icon, title, children }: { icon: string; title: string; children?: React.ReactNode }) {
  return (
    <header className="cart-group-head">
      <h3><i className={'fa-solid ' + icon} aria-hidden="true" />{title}</h3>
      {children}
    </header>
  );
}

export function EmptyBox({ icon, text, children }: { icon: string; text: string; children?: React.ReactNode }) {
  return (
    <div className="card cart-empty">
      <i className={'fa-solid ' + icon} aria-hidden="true" />
      <p className="muted">{text}</p>
      {children}
    </div>
  );
}
