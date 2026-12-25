import { useCallback } from 'react';

import type { PartnerApi } from '@/shared/api/partner-api';
import type { PartnerData, PartnerType } from '@/shared/api/partner-contract';
import { partnerErrorMessage } from '@/shared/api/partner-errors';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';

export interface UsePartnerListParams {
  readonly api: PartnerApi;
  readonly workspaceId: string;
  /** Só os parceiros deste tipo; sem ele, os dois tipos. */
  readonly type?: PartnerType;
}

/** Os parceiros do workspace no serviço `process`; trocar o tipo lê a lista de novo. */
export function usePartnerList({
  api,
  workspaceId,
  type,
}: UsePartnerListParams): PagedList<PartnerData> {
  const readPage = useCallback(
    () => api.listPartners({ workspaceId, type }),
    [api, workspaceId, type],
  );
  return usePagedList({ readPage, messageOf: partnerErrorMessage });
}
