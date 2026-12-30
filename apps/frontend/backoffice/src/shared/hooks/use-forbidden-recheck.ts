import { useEffect } from 'react';

import { segment as pathSegment } from '@/shared/api/board-routes';
import { onWorkspaceForbidden } from '@/shared/api/forbidden-responses';

import { shouldRereadSession } from './session-reread';

const FORBIDDEN_REREAD_STORAGE_PREFIX = 'bo_forbidden_session_reread:';

export interface UseForbiddenRecheckParams {
  readonly workspaceId: string | undefined;
  readonly recheck: () => void;
}

/**
 * Relê a sessão quando um serviço recusa o acesso no espaço ativo: se o espaço saiu do acesso, a sessão abre outro; se
 * continua, faltava só a permissão, e a tela mostra o erro dela.
 */
export function useForbiddenRecheck({
  workspaceId,
  recheck,
}: UseForbiddenRecheckParams): void {
  useEffect(() => {
    if (workspaceId === undefined) {
      return;
    }
    return onWorkspaceForbidden((segment) => {
      const isActive = segment === pathSegment(workspaceId);
      const key = `${FORBIDDEN_REREAD_STORAGE_PREFIX}${workspaceId}`;
      if (isActive && shouldRereadSession(key)) {
        recheck();
      }
    });
  }, [workspaceId, recheck]);
}
