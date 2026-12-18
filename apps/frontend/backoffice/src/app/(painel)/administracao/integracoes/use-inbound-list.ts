import { useCallback } from 'react';
import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { Page } from '@/shared/api/board-contract';
import type { InboundIntegrationData } from '@/shared/api/inbound-integration-contract';
import { inboundErrorMessage } from '@/shared/api/inbound-integration-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';

/**
 * As integrações de entrada do workspace no serviço `integration`. A lista não pagina no contrato, então a página é a
 * única e `nextCursor` fica `null`, na mesma forma das outras listas da tela.
 */
export function useInboundList(
  workspaceId: string,
): PagedList<InboundIntegrationData> {
  const { inboundIntegrations: api } = usePanelApi();
  const readPage = useCallback(async (): Promise<
    ApiResult<Page<InboundIntegrationData>>
  > => {
    const result = await api.listIntegrations({ workspaceId });
    return result.ok
      ? succeeded({ items: result.value, nextCursor: null })
      : result;
  }, [api, workspaceId]);
  return usePagedList({ readPage, messageOf: inboundErrorMessage });
}
