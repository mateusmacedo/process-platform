import { isFilledText, isRecord } from '@/shared/process/stored-values';

import type { ApiResult } from './api-result';
import { call, segment } from './board-routes';
import type { HttpClient } from './http-client';
import { type OnRun, runPath } from './run-paths';
import type { TaskCandidate } from './task-candidates-contract';

/** O pedido de uma atividade avulsa, que não está no desenho do processo; a chave da intenção o identifica. */
export interface AdHocActivity extends OnRun {
  readonly idempotencyKey: string;
  readonly name: string;
  readonly instructions?: string;
  /** O prazo (ISO 8601 em UTC), que só informa: a atividade vencida continua aberta. */
  readonly dueAt?: string;
  /** Quem pode assumi-la; vazio, ela é de ninguém até quem distribui as tarefas indicar alguém. */
  readonly candidates: readonly TaskCandidate[];
}

/** O pedido de cancelar uma atividade avulsa aberta. */
export interface AdHocCancellation extends OnRun {
  readonly idempotencyKey: string;
  readonly activationId: string;
}

/** O recibo do pedido: a chave dele, que a linha do tempo da execução também traz. */
export interface AdHocReceipt {
  readonly requestId: string;
}

/** As atividades avulsas de uma execução: o serviço aceita o pedido (`202`), e o processo o aplica depois. */
export interface RunAdHocApi {
  readonly openAdHoc: (
    activity: AdHocActivity,
  ) => Promise<ApiResult<AdHocReceipt>>;
  readonly cancelAdHoc: (
    cancellation: AdHocCancellation,
  ) => Promise<ApiResult<AdHocReceipt>>;
}

function toAdHocReceipt(value: unknown): AdHocReceipt | null {
  if (!isRecord(value) || !isFilledText(value.requestId)) {
    return null;
  }
  return { requestId: value.requestId };
}

/** O cliente das atividades avulsas, parte do cliente de execuções. */
export function createRunAdHocApi(client: HttpClient): RunAdHocApi {
  return {
    openAdHoc: (activity) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${runPath(activity)}/ad-hoc-activities`,
          body: {
            name: activity.name,
            instructions: activity.instructions,
            dueAt: activity.dueAt,
            candidates: activity.candidates,
          },
          idempotencyKey: activity.idempotencyKey,
        },
        read: toAdHocReceipt,
      }),
    cancelAdHoc: (cancellation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${runPath(cancellation)}/ad-hoc-activities/${segment(cancellation.activationId)}/cancellations`,
          idempotencyKey: cancellation.idempotencyKey,
        },
        read: toAdHocReceipt,
      }),
  };
}
