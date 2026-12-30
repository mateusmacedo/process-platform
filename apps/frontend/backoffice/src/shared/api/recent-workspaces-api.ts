import { withAccessFailures } from './access-failures';
import { call, type Keyed, nothing, segment } from './access-routes';
import type { ApiResult } from './api-result';
import { createHttpClient } from './http-client';

export interface RecentWorkspaceSave extends Keyed {
  readonly workspaceId: string;
}

const SAME_ORIGIN = '';

/** Guarda na conta de quem está logado o espaço que passou a ser o último usado. */
export function saveRecentWorkspace({
  workspaceId,
  idempotencyKey,
}: RecentWorkspaceSave): Promise<ApiResult<void>> {
  return call({
    client: withAccessFailures(createHttpClient({ baseUrl: SAME_ORIGIN })),
    request: {
      method: 'PUT',
      path: `/me/recent-workspaces/${segment(workspaceId)}`,
      idempotencyKey,
    },
    read: nothing,
  });
}
