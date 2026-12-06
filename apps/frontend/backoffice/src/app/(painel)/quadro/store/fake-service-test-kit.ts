import type { ApiResult } from '@/shared/api/api-result';

import { createFakeBoardService } from './board-service-test-kit';
import { BOARD_SEED, WORKSPACE_ID } from './command-store-test-kit';

export const ON_BOARD = { workspaceId: WORKSPACE_ID, boardId: 'b-1' };

/** O serviço simulado semeado, com chaves de intenção novas a cada uso e o atalho da rota de um card. */
export function setupFake(seed = BOARD_SEED) {
  const service = createFakeBoardService();
  service.seed(seed);
  let keys = 0;
  const key = () => {
    keys += 1;
    return { idempotencyKey: `key-${keys}` };
  };
  const onCard = (cardId: string) => ({ workspaceId: WORKSPACE_ID, cardId });
  return { service, key, onCard };
}

export function failureOf<T>(result: ApiResult<T>) {
  return result.ok ? undefined : result.error;
}
