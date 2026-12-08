import { type AnsweringClient, clientAnswering } from './api-test-kit';
import { type CardExtrasApi, createCardExtrasApi } from './card-extras-api';

export const ON_CARD = { workspaceId: 'w-1', cardId: 'k-1' };

export const COMMAND = { idempotencyKey: 'key-1' };

export const CARD_URL = '/panel-api/v1/workspaces/w-1/cards/k-1';

/** O cliente dos extras do cartão sobre um `fetch` que responde sempre o mesmo. */
export interface ExtrasSetup extends AnsweringClient {
  readonly api: CardExtrasApi;
}

export function setupExtras(answer: () => Response): ExtrasSetup {
  const answering = clientAnswering(answer);
  return { ...answering, api: createCardExtrasApi(answering.client) };
}
