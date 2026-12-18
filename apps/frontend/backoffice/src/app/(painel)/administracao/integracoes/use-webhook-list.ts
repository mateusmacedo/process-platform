import { useCallback } from 'react';
import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { Page } from '@/shared/api/board-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { WebhookData } from '@/shared/api/webhook-contract';
import { webhookErrorMessage } from '@/shared/api/webhook-errors';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';

/**
 * As inscrições do workspace no serviço `integration`. A lista não pagina no contrato, então a página é a única e
 * `nextCursor` fica `null`; o hook ganha a mesma forma das outras listas da tela.
 */
export function useWebhookList(workspaceId: string): PagedList<WebhookData> {
  const { webhooks: api } = usePanelApi();
  const readPage = useCallback(async (): Promise<
    ApiResult<Page<WebhookData>>
  > => {
    const result = await api.listWebhooks({ workspaceId });
    return result.ok
      ? succeeded({ items: result.value, nextCursor: null })
      : result;
  }, [api, workspaceId]);
  return usePagedList({ readPage, messageOf: webhookErrorMessage });
}
