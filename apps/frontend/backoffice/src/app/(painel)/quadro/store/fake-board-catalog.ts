import type { BoardCatalogApi } from '@/shared/api/board-catalog-api';

import { createFakeBoardLabels } from './fake-board-labels';
import type { FakeWorld } from './fake-board-world';
import { createFakeCardTypes } from './fake-card-types';

/** Os tipos de cartão e as etiquetas do quadro. */
export function createFakeBoardCatalog(world: FakeWorld): BoardCatalogApi {
  return {
    ...createFakeCardTypes(world),
    ...createFakeBoardLabels(world),
  };
}
