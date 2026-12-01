import { completed, type ScriptStep } from './board-script';
import { ANA, BRUNO } from './purchases-cards';

export interface QuotedParams {
  readonly cardId: string;
  /** Dia em que as cotações fecharam e o orçamento foi reservado, `AAAA-MM-DD`. */
  readonly day: string;
  readonly supplier: string;
  /** Valor fechado com o fornecedor, como a pessoa o digita. */
  readonly amount: string;
  /** Data de entrega combinada, `AAAA-MM-DD`. */
  readonly delivery: string;
  /** Número da reserva de orçamento. */
  readonly reservation: string;
}

/** As duas frentes do paralelo, no mesmo dia: Compras fecha as cotações e o Financeiro reserva o orçamento. */
export function quotedAndReserved(params: QuotedParams): readonly ScriptStep[] {
  const { cardId, day } = params;
  return [
    completed({
      at: `${day}T13:00:00.000Z`,
      cardId,
      by: ANA,
      stepRef: 'quotes',
      values: {
        fornecedor: params.supplier,
        valor_fechado: params.amount,
        entrega: params.delivery,
      },
    }),
    completed({
      at: `${day}T15:00:00.000Z`,
      cardId,
      by: BRUNO,
      stepRef: 'budget',
      values: { reserva: params.reservation },
    }),
  ];
}

export interface PaidParams {
  readonly cardId: string;
  /** Dia do pagamento, `AAAA-MM-DD`. */
  readonly day: string;
  /** Número da ordem de pagamento. */
  readonly order: string;
  /** Valor pago, como a pessoa o digita. */
  readonly amount: string;
}

/** O subprocesso de pagamento inteiro: a ordem emitida de manhã e o comprovante conferido à tarde. */
export function paid(params: PaidParams): readonly ScriptStep[] {
  const { cardId, day } = params;
  return [
    completed({
      at: `${day}T13:00:00.000Z`,
      cardId,
      by: BRUNO,
      stepRef: 'payment/pay-order',
      values: { numero: params.order, valor_pago: params.amount },
    }),
    completed({
      at: `${day}T18:00:00.000Z`,
      cardId,
      by: BRUNO,
      stepRef: 'payment/pay-check',
      values: { conferido: true },
    }),
  ];
}

export interface ReceivedParams {
  readonly cardId: string;
  /** Quem pediu a compra e confere a entrega. */
  readonly by: string;
  /** Dia da entrega, `AAAA-MM-DD`. */
  readonly day: string;
}

/** Quem pediu confere a entrega, sem ressalva. */
export function received({ cardId, by, day }: ReceivedParams): ScriptStep {
  return completed({
    at: `${day}T15:00:00.000Z`,
    cardId,
    by,
    stepRef: 'receive',
    values: { recebido_em: day, conforme: true },
  });
}
