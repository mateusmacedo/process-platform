import { succeeded } from '@/shared/api/api-result';
import type { CapacityWaitData } from '@/shared/api/board-contract';
import type { CardProcessApi } from '@/shared/api/card-process-api';

import { refusal } from './fake-board-records';
import { cardOf } from './fake-board-views';
import type { FakeWorld } from './fake-board-world';
import { blankCard, changedCard, withCardInColumn } from './fake-card-core';

const DELEGATED_TITLE = 'Etapa delegada';
/** O prazo padrão da espera por vaga no `board`. */
const CAPACITY_WAIT_TIMEOUT_MS = 24 * 60 * 60 * 1000;

interface RequeueParams {
  readonly wait: CapacityWaitData;
  /** O instante da nova tentativa (ISO 8601). */
  readonly at: string;
}

/** A espera vencida de volta ao fim da fila, chegando agora, com o prazo contado de novo. */
function requeued({ wait, at }: RequeueParams): CapacityWaitData {
  const deadline = new Date(Date.parse(at) + CAPACITY_WAIT_TIMEOUT_MS);
  return {
    ...wait,
    since: at,
    deadline: deadline.toISOString(),
    state: 'waiting',
  };
}

/**
 * O início à mão, a delegação e a nova tentativa da espera por vaga, como o `board` os faz no que o quadro sente: a
 * reserva da execução no card (com o início pendente), o card filho no fim da coluna do dono, com a tarefa em
 * `delegatedTaskId`, e a espera vencida de volta à fila, com prazo novo.
 */
export function createFakeCardProcess(world: FakeWorld): CardProcessApi {
  return {
    startCardRun: (start) =>
      world.handle({
        call: { method: 'startCardRun', ...start },
        run: () =>
          world.onCard({
            cardId: start.cardId,
            run: ({ card }) =>
              card.runId === null
                ? changedCard({
                    world,
                    cardId: card.id,
                    change: (current) => ({
                      ...current,
                      runId: `run-${current.id}`,
                      startPending: true,
                    }),
                  })
                : refusal({ status: 409, code: 'card_has_active_run' }),
          }),
      }),
    delegateTask: (delegation) =>
      world.handle({
        call: { method: 'delegateTask', ...delegation },
        run: () =>
          world.onCard({
            cardId: delegation.cardId,
            run: ({ board, card: owner }) => {
              const child = {
                ...blankCard({
                  world,
                  draft: { columnId: owner.columnId, title: DELEGATED_TITLE },
                }),
                parentId: owner.id,
                delegatedTaskId: delegation.taskId,
              };
              const placed = world.changeColumn({
                columnId: owner.columnId,
                change: (column) => withCardInColumn({ column, card: child }),
              });
              return succeeded(
                cardOf({ board: placed?.board ?? board, card: child }),
              );
            },
          }),
      }),
    retryCapacityWait: (retry) =>
      world.handle({
        call: { method: 'retryCapacityWait', ...retry },
        run: () =>
          world.onCard({
            cardId: retry.cardId,
            run: ({ card }) => {
              const wait = card.capacityWait;
              if (wait?.state !== 'expired') {
                return refusal({
                  status: 409,
                  code: 'capacity_wait_not_expired',
                });
              }
              return changedCard({
                world,
                cardId: card.id,
                change: (current) => ({
                  ...current,
                  capacityWait: requeued({ wait, at: world.now() }),
                }),
              });
            },
          }),
      }),
  };
}
