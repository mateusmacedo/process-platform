import { succeeded } from '@/shared/api/api-result';
import type { CardProcessApi } from '@/shared/api/card-process-api';

import { refusal } from './fake-board-records';
import { cardOf } from './fake-board-views';
import type { FakeWorld } from './fake-board-world';
import { blankCard, changedCard, withCardInColumn } from './fake-card-core';

const DELEGATED_TITLE = 'Etapa delegada';

/**
 * O início à mão e a delegação, como o `board` os faz no que o quadro sente: a reserva da execução no card (com o
 * início pendente) e o card filho no fim da coluna do dono, com a tarefa em `delegatedTaskId`.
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
  };
}
