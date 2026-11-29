import { useModalBehavior, ModalBackdrop } from '../components/Modal';
import type { Session } from '../api';
import { PluginPage } from '../pages/PluginPage';

export function PluginModal({ id, cart, setCart, session, openCart, openAuth, onClose }: {
  id: string;
  cart: string[];
  setCart: (c: string[]) => void;
  session: Session | null;
  openCart: () => void;
  openAuth: (m: 'login' | 'register') => void;
  onClose: () => void;
}) {
  useModalBehavior(onClose);

  return (
    <ModalBackdrop onClose={onClose}>
      <div className="modal plugin-modal" role="dialog" aria-modal="true" aria-labelledby="plugin-modal-title">
        <div className="modal-head">
          <h2 id="plugin-modal-title">Detalhes do plugin</h2>
          <button type="button" className="icon-btn" onClick={onClose} aria-label="Fechar detalhes do plugin" autoFocus>
            <i className="fa-solid fa-xmark" aria-hidden="true" />
          </button>
        </div>
        <div className="modal-body">
          <PluginPage id={id} cart={cart} setCart={setCart} session={session} openCart={openCart} openAuth={openAuth} />
        </div>
      </div>
    </ModalBackdrop>
  );
}
