import { succeeded } from '@/shared/api/api-result';
import type { BoardCatalogApi } from '@/shared/api/board-catalog-api';
import type { BoardLegacyApi } from '@/shared/api/legacy-api';
import { isRecord } from '@/shared/process/stored-values';

import { createFakeBoardLabels } from './fake-board-labels';
import { NOT_FOUND, refusal } from './fake-board-records';
import { summaryOf } from './fake-board-views';
import type { FakeWorld } from './fake-board-world';
import { createFakeCardTypes } from './fake-card-types';

/** Os tipos de cartão e as etiquetas do quadro, e o campo de transição dele. */
export function createFakeBoardCatalog(
  world: FakeWorld,
): BoardCatalogApi & BoardLegacyApi {
  return {
    ...createFakeCardTypes(world),
    ...createFakeBoardLabels(world),
    storeLegacyBindings: (choice) =>
      world.handle({
        call: { method: 'storeLegacyBindings', ...choice },
        run: () => {
          const next = world.changeBoard({
            boardId: choice.boardId,
            change: (board) => ({
              ...board,
              legacyBindings: isRecord(choice.value) ? choice.value : null,
              revision: board.revision + 1,
            }),
          });
          return next ? succeeded(summaryOf(next)) : refusal(NOT_FOUND);
        },
      }),
  };
}
