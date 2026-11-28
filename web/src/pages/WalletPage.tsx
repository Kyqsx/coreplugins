import { useEffect, useState } from 'react';
import { api, brl, MAX_DEPOSIT, MIN_DEPOSIT, parseBRL } from '../api';
import type { DepositQuote, WalletView } from '../api';
import { PageHead, SecHead } from '../components/PageParts';
import { msg } from '../lib/format';
import { go } from '../router';

// ---------- saldo / depósito ----------
export const TX_LABEL: Record<string, string> = { DEPOSIT: 'Depósito', BONUS: 'Bônus', PURCHASE: 'Compra', REFUND: 'Estorno', ADMIN_CREDIT: 'Crédito', ADMIN_DEBIT: 'Débito', CHECKIN: 'Check-in' };

export const PRESETS = [10, 25, 50, 100];

export function WalletPage() {
  const [wallet, setWallet] = useState<WalletView | null>(null);
  const [err, setErr] = useState('');
  const [amount, setAmount] = useState('');
  const [couponInput, setCouponInput] = useState('');
  const [dq, setDq] = useState<DepositQuote | null>(null);
  const [couponErr, setCouponErr] = useState('');
  const [busy, setBusy] = useState(false);
  useEffect(() => { api.wallet().then(setWallet).catch(e => setErr(msg(e))); }, []);

  const cents = parseBRL(amount);
  const valid = cents !== null && cents >= MIN_DEPOSIT && cents <= MAX_DEPOSIT;

  // prévia do bônus (o servidor calcula; aqui só mostramos)
  useEffect(() => {
    setDq(null); setCouponErr('');
    if (!valid || cents === null) return;
    let alive = true;
    const t = setTimeout(() => {
      api.depositQuote(cents, couponInput.trim() || null).then(q => { if (alive) setDq(q); }).catch(e => { if (alive) setCouponErr(msg(e)); });
    }, 400);
    return () => { alive = false; clearTimeout(t); };
  }, [cents, valid, couponInput]);

  const deposit = async () => {
    if (!valid || cents === null) return;
    setErr(''); setBusy(true);
    try { const o = await api.deposit(cents, couponInput.trim() || null); go('#/pedido/' + o.id); }
    catch (x) { setErr(msg(x)); }
    finally { setBusy(false); }
  };

  return (
    <div className="stack">
      <PageHead icon="fa-wallet" kicker="Carteira" title="Meu saldo" />
      {err && <p className="notice bad" role="alert">{err}</p>}
      <div className="cart-layout">
        <div className="cart-main">
          <section className="cta balance-cta" aria-label="Saldo disponível">
            <img className="cta-isle" src="/art/coins.svg" alt="" />
            <div>
              <span className="kicker-sm">Saldo disponível</span>
              <span className="balance-amount">{wallet ? brl(wallet.balanceCents) : '…'}</span>
              <p className="muted">Use o saldo para pagar plugins no carrinho, sem gerar PIX a cada compra.</p>
            </div>
          </section>

          <section className="card">
            <SecHead icon="fa-list" title="Extrato" />
            {wallet && wallet.transactions.length === 0 && <p className="muted">Nenhuma movimentação ainda.</p>}
            {wallet && wallet.transactions.length > 0 && <div className="scroll"><table className="transactions-table">
              <thead><tr><th>Data</th><th>Tipo</th><th>Descrição</th><th>Valor</th></tr></thead>
              <tbody>{wallet.transactions.map(t => (
                <tr key={t.id}>
                  <td>{new Date(t.createdAt).toLocaleString('pt-BR')}</td>
                  <td>{TX_LABEL[t.type] ?? t.type}</td>
                  <td title={t.description ?? '—'}>{t.orderId ? <a href={'#/pedido/' + t.orderId}>{t.description ?? '—'}</a> : (t.description ?? '—')}</td>
                  <td className={'price ' + (t.amountCents >= 0 ? 'disc' : 'neg')}>{t.amountCents >= 0 ? '+ ' : '− '}{brl(Math.abs(t.amountCents))}</td>
                </tr>))}</tbody>
            </table></div>}
          </section>
        </div>

        <aside className="cart-side" aria-label="Depositar">
          <section className="side-box">
            <h3>Depositar</h3>
            <div className="chips" role="group" aria-label="Valores rápidos">
              {PRESETS.map(v => <button key={v} className={'chip' + (cents === v * 100 ? ' on' : '')} onClick={() => setAmount(String(v))}>{brl(v * 100)}</button>)}
            </div>
            <label className="f">Outro Valor
              <input type="text" inputMode="decimal" value={amount} onChange={e => setAmount(e.target.value)} placeholder="Ex.: 30,00" />
            </label>
            <label className="f">Cupom de bônus
              <input type="text" value={couponInput} onChange={e => setCouponInput(e.target.value)} maxLength={32} autoCapitalize="characters" />
            </label>
            {couponErr && <p className="notice bad" role="alert">{couponErr}</p>}
            {dq && !couponErr && (
              <p className="notice" role="status">
                Você paga <b>{brl(dq.amountCents)}</b>{dq.bonusCents > 0 ? <> e recebe <b>{brl(dq.creditCents)}</b> de saldo (bônus de {brl(dq.bonusCents)} do cupom {dq.couponCode})</> : <> e recebe <b>{brl(dq.creditCents)}</b> de saldo</>}.
              </p>
            )}
            <button className="btn primary block" onClick={deposit} disabled={!valid || busy || !!couponErr}>
              {busy ? <><i className="fa-solid fa-spinner fa-spin" aria-hidden="true" /> Gerando PIX…</> : <><i className="fa-brands fa-pix" aria-hidden="true" /> Depositar com PIX</>}
            </button>
          </section>
        </aside>
      </div>
    </div>
  );
}
