import type { Order } from '../api';
import { ModalBackdrop, useModalBehavior } from '../components/Modal';
import { go } from '../router';

// ---------- modal de pagamento aprovado ----------
export function PaidModal({ order, onClose }: { order: Order; onClose: () => void }) {
  useModalBehavior(onClose);
  return (
    <ModalBackdrop onClose={onClose}>
      <div className="modal paid-modal" role="dialog" aria-modal="true" aria-labelledby="paid-title">
        <img className="deco deco-br" src="/art/island-big.svg" alt="" aria-hidden="true" />
        <div className="modal-head">
          <h2 id="paid-title"><i className="fa-solid fa-circle-check" aria-hidden="true" /> {order.paidWithBalance ? 'Compra concluída!' : 'Pagamento confirmado!'}</h2>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Fechar" autoFocus><i className="fa-solid fa-xmark" aria-hidden="true" /></button>
        </div>
        <div className="modal-body">
          <p>{order.paidWithBalance ? 'Sua compra foi paga com o saldo.' : 'Recebemos o seu PIX.'} Seus plugins já estão na sua conta.</p>
          <p className="muted">Pedido #{order.id}</p>
        </div>
        <div className="modal-foot">
          <a className="btn primary" href="#/area" onClick={onClose}>Ir para a Área do Cliente</a>
          <button type="button" className="link-continue" onClick={() => { onClose(); go('#/'); }}>Continuar comprando</button>
        </div>
      </div>
    </ModalBackdrop>
  );
}
