import {
  type ApiFailure,
  type ApiResult,
  failed,
  kindOfStatus,
  succeeded,
} from './api-result';
import type { Page } from './board-contract';
import type { RunMessage, RunSignal } from './run-api';
import type {
  PendingKind,
  RunData,
  RunPending,
  SignalReceipt,
} from './run-contract';

/** Quando os pedidos do falso foram feitos e por quem. */
export const FAKE_REQUESTED_AT = '2026-12-10T12:00:00.000Z';
const FAKE_REQUESTER = 'person-1';

export interface RunRefusalParams {
  readonly status: number;
  readonly code: string;
}

/** Uma recusa do `run` com o `code` e o status dados. */
export function runRefusal({ status, code }: RunRefusalParams): ApiFailure {
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: { type: code, title: code, status },
  });
}

export const NOT_FOUND = runRefusal({ status: 404, code: 'not_found' });

export interface PagingParams<T> {
  readonly items: readonly T[];
  readonly cursor?: string;
  readonly size: number;
}

/** A página da lista pelo cursor, que é a posição do primeiro item. */
export function pageOf<T>({ items, cursor, size }: PagingParams<T>): Page<T> {
  const start = cursor ? Number(cursor) : 0;
  const end = start + size;
  return {
    items: items.slice(start, end),
    nextCursor: end < items.length ? String(end) : null,
  };
}

/** O pedido de controle que o motor ainda não confirmou, como o serviço o devolve. */
export function fakePending(kind: PendingKind): RunPending {
  return {
    kind,
    requestedBy: FAKE_REQUESTER,
    reason: null,
    requestedAt: FAKE_REQUESTED_AT,
  };
}

/**
 * O que cada pedido faz com a execução, ou por que ela o recusa. Numa execução filha, pausar e retomar são da mãe
 * (`run_is_child`), e cancelar vale.
 */
export function intervened(
  run: RunData,
  kind: PendingKind,
): ApiResult<RunData> {
  const closed = run.lifecycle === 'closed' || run.lifecycle === 'cancelling';
  if (closed) {
    return runRefusal({ status: 409, code: 'run_closed' });
  }
  if (kind !== 'cancel' && run.parentRunId !== null) {
    return runRefusal({ status: 409, code: 'run_is_child' });
  }
  if (kind === 'pause' && run.lifecycle === 'paused') {
    return runRefusal({ status: 409, code: 'run_paused' });
  }
  if (kind === 'resume' && run.lifecycle !== 'paused') {
    return runRefusal({ status: 409, code: 'run_not_paused' });
  }
  const lifecycle = kind === 'cancel' ? 'cancelling' : run.lifecycle;
  return succeeded({ ...run, lifecycle, pending: fakePending(kind) });
}

/** Por que o serviço recusa o sinal; `null` quando ele o aceita. */
export function signalRefusal(
  run: RunData,
  signal: RunSignal,
): ApiFailure | null {
  if (run.lifecycle === 'closed' || run.lifecycle === 'cancelling') {
    return runRefusal({ status: 409, code: 'run_closed' });
  }
  const activation = run.activations.find(
    (item) => item.activationId === signal.activationId,
  );
  const waits =
    activation?.waiting === 'signal' &&
    (activation.eventName === undefined ||
      activation.eventName === signal.eventName);
  return waits
    ? null
    : runRefusal({ status: 409, code: 'activation_not_waiting' });
}

/** Por que o serviço recusa a mensagem; `null` quando ele a aceita. */
export function messageRefusal(
  run: RunData,
  message: RunMessage,
): ApiFailure | null {
  if (run.lifecycle === 'closed' || run.lifecycle === 'cancelling') {
    return runRefusal({ status: 409, code: 'run_closed' });
  }
  const awaited = run.messageSubscriptions.some(
    (item) =>
      item.activationId === message.activationId &&
      item.messageName === message.messageName,
  );
  return awaited
    ? null
    : runRefusal({ status: 409, code: 'activation_not_waiting' });
}

/** O sinal aceito: a chave da intenção devolve o mesmo recibo com o mesmo pedido, e é recusada com outro. */
export interface AcceptedSignal {
  readonly request: string;
  readonly receipt: SignalReceipt;
}
