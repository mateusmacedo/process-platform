import type { ApiResult } from './api-result';
import type { CardData } from './board-contract';
import { toCard } from './board-contract-readers';
import {
  type Command,
  call,
  cardPath,
  commandHeaders,
  type OnCard,
} from './board-routes';
import type { HttpClient } from './http-client';

/** O início à mão de um processo vinculado ao quadro, pelo vínculo. */
export interface CardRunStart extends OnCard, Command {
  readonly bindingKey: string;
}

/** A etapa do processo do cartão entregue a um cartão filho novo. */
export interface TaskDelegation extends OnCard, Command {
  /** A tarefa da etapa, no formato `<runId>.<activationId>`. */
  readonly taskId: string;
}

/** A nova tentativa da espera por vaga vencida; `revision`, quando vier, vai no `If-Match`. */
export interface CapacityWaitRetry extends OnCard, Command {}

/**
 * O que o `board` faz com o processo do cartão: reservar a execução de um início à mão, delegar uma etapa e tentar de
 * novo a espera por vaga vencida.
 */
export interface CardProcessApi {
  /** `202` com o cartão já com a execução reservada (`runId` e `startPending`). */
  readonly startCardRun: (start: CardRunStart) => Promise<ApiResult<CardData>>;
  /** `201` com o cartão filho, no fim da coluna do dono, com a tarefa em `delegatedTaskId`. */
  readonly delegateTask: (
    delegation: TaskDelegation,
  ) => Promise<ApiResult<CardData>>;
  /** `200` com o cartão, a espera de volta ao fim da fila e o prazo novo; `409 capacity_wait_not_expired` sem vencer. */
  readonly retryCapacityWait: (
    retry: CapacityWaitRetry,
  ) => Promise<ApiResult<CardData>>;
}

export function createCardProcessApi(client: HttpClient): CardProcessApi {
  return {
    startCardRun: (start) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${cardPath(start)}/runs`,
          body: { bindingKey: start.bindingKey },
          idempotencyKey: start.idempotencyKey,
        },
        read: toCard,
      }),
    delegateTask: (delegation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${cardPath(delegation)}/delegations`,
          body: { taskId: delegation.taskId },
          idempotencyKey: delegation.idempotencyKey,
        },
        read: toCard,
      }),
    retryCapacityWait: (retry) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${cardPath(retry)}/capacity-retries`,
          ...commandHeaders(retry),
        },
        read: toCard,
      }),
  };
}
