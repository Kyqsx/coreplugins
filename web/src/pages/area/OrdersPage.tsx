import { brl } from '../../api';
import type { Order } from '../../api';
import { PageHead, SecHead } from '../../components/PageParts';
import { label } from '../../lib/format';

export function OrdersPage({ orders, ready }: { orders: Order[]; ready: boolean }) {
  return (
    <div className="stack">
      <PageHead icon="fa-receipt" kicker="Histórico" title="Pedidos" />
      <section className="card">
        <SecHead icon="fa-list" title="Histórico de pedidos" />
        {!ready && <p className="muted">Carregando…</p>}
        {ready && orders.length === 0 && <p className="muted">Nenhum pedido ainda.</p>}
        {orders.length > 0 && <div className="scroll"><table className="transactions-table orders-table">
          <thead><tr><th>Data</th><th>Pedido</th><th>Situação</th><th>Valor</th></tr></thead>
          <tbody>{orders.map(o => (
            <tr key={o.id}>
              <td>{new Date(o.createdAt).toLocaleString('pt-BR')}</td>
              <td>
                <a href={'#/pedido/' + o.id}>Pedido #{o.id}</a>
                <small className="order-items">{o.kind === 'DEPOSIT' ? 'Depósito de saldo' : o.items.map(i => i.name).join(', ')}</small>
              </td>
              <td><span className={'status ' + o.status}>{label(o.status)}</span></td>
              <td className="price">{brl(o.totalCents)}</td>
            </tr>
          ))}</tbody>
        </table></div>}
      </section>
    </div>
  );
}
