import type { ApiResult } from '@/shared/api/api-result';

import {
  createFakeBoardService,
  type FakeBoardService,
  type ReceivedCall,
} from './board-service-test-kit';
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

/** A última chamada que o serviço simulado recebeu. */
export function lastCall(service: FakeBoardService): ReceivedCall | undefined {
  return service.calls.at(-1);
}
