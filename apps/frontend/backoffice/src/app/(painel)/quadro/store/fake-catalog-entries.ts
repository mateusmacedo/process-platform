import type { ApiResult } from '@/shared/api/api-result';

import type { FakeBoard } from './fake-board-records';
import type { FakeWorld } from './fake-board-world';

export interface CatalogEntry<T> {
  readonly board: FakeBoard;
  readonly entry: T;
}

/** O item do catálogo pedido, no quadro dele, com a revisão do `If-Match` quando a rota a confere. */
export interface CatalogRequest {
  readonly boardId: string;
  readonly revision?: number;
}

export interface OnEntryParams<R, E, T> {
  readonly world: FakeWorld;
  readonly request: R;
  readonly run: (found: CatalogEntry<E>) => ApiResult<T>;
}
