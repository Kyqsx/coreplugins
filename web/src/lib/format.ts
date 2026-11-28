import { ApiError } from '../api';
import type { Order, ServerView } from '../api';

export const msg = (e: unknown) => (e instanceof ApiError ? e.message : 'Algo deu errado. Tente de novo.');

export const label = (s: Order['status']) => ({ PENDING: 'Aguardando pagamento', PAID: 'Pago', EXPIRED: 'Expirado', CANCELLED: 'Cancelado', CREDITED: 'Convertido em saldo' }[s]);

export const dateBR = (iso: string) => new Date(iso).toLocaleDateString('pt-BR');

export const fmtMB = (b: number) => (b >= 1048576 ? (b / 1048576).toFixed(1).replace('.', ',') + ' MB' : Math.max(1, Math.round(b / 1024)) + ' KB');

export const serverName = (s: ServerView) => (s.label ? s.label + ' — ' : '') + s.ip + ':' + s.port;
