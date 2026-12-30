import { useCallback } from 'react';
import type { RevisionSummary } from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';
import { type PagedList, usePagedList } from '@/shared/hooks/use-paged-list';
import type { ProcessSource } from './use-process-versions';

export type RevisionHistory = PagedList<RevisionSummary>;

export interface UseRevisionHistoryParams {
  readonly source: ProcessSource;
  readonly processId: string;
}

/** As revisões do rascunho, da mais nova para a mais antiga, uma página por vez. */
export function useRevisionHistory({
  source,
  processId,
}: Readonly<UseRevisionHistoryParams>): RevisionHistory {
  const readPage = useCallback(
    (cursor?: string) =>
      source.api.listRevisionPage({
        workspaceId: source.workspaceId,
        processId,
        cursor,
      }),
    [source, processId],
  );
  return usePagedList({ readPage, messageOf: processErrorMessage });
}
