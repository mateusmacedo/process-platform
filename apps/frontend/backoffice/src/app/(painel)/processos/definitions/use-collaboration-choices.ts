import { useCallback } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { type ApiError, type ApiResult, failed } from '@/shared/api/api-result';
import type { Page } from '@/shared/api/board-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { PartnerApi } from '@/shared/api/partner-api';
import type { PartnerData } from '@/shared/api/partner-contract';
import { partnerErrorMessage } from '@/shared/api/partner-errors';
import type { NodeType } from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';

const FORBIDDEN = 403;

const NO_WORKSPACE = failed({ kind: 'not-found' });

const NO_PARTNER_PERMISSION =
  'Você não tem permissão para ver os parceiros deste espaço.';

function partnersMessage(error: ApiError): string {
  return error.status === FORBIDDEN
    ? NO_PARTNER_PERMISSION
    : partnerErrorMessage(error);
}

function onePage<T>(result: ApiResult<readonly T[]>): ApiResult<Page<T>> {
  return result.ok
    ? { ok: true, value: { items: result.value, nextCursor: null } }
    : result;
}

/** O que a aba da colaboração lê do serviço `process`; cada leitura espera e falha por si. */
export interface CollaborationChoices {
  /** As empresas e os papéis que um participante pode representar. */
  readonly partners: PagedList<PartnerData>;
  /** O catálogo de nós, que diz de que lado de um fluxo de mensagem cada tipo pode ficar. */
  readonly nodeTypes: PagedList<NodeType>;
}

export function useCollaborationChoices(
  partnerApi: PartnerApi,
): CollaborationChoices {
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  const { processes } = usePanelApi();
  const readPartners = useCallback(
    async () =>
      workspaceId === undefined
        ? NO_WORKSPACE
        : partnerApi.listPartners({ workspaceId }),
    [partnerApi, workspaceId],
  );
  const readNodeTypes = useCallback(
    async () =>
      workspaceId === undefined
        ? NO_WORKSPACE
        : onePage(await processes.listNodeTypes({ workspaceId })),
    [processes, workspaceId],
  );
  return {
    partners: usePagedList({
      readPage: readPartners,
      messageOf: partnersMessage,
    }),
    nodeTypes: usePagedList({
      readPage: readNodeTypes,
      messageOf: processErrorMessage,
    }),
  };
}
