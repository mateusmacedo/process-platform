import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { RunApi } from '@/shared/api/run-api';
import type { TimelineEntry } from '@/shared/api/run-contract';

export interface TimelinePagesParams {
  readonly api: Pick<RunApi, 'listTimeline'>;
  readonly workspaceId: string;
  readonly runId: string;
  /** Quantas páginas ler, no mínimo uma; a leitura para antes se a linha do tempo acabar. */
  readonly pages: number;
}

export interface TimelinePages {
  /** Do fato mais recente ao mais antigo. */
  readonly items: readonly TimelineEntry[];
  /** `null` quando não há mais fatos antigos. */
  readonly nextCursor: string | null;
  /** Quantas páginas vieram. */
  readonly pages: number;
}

/**
 * Lê as primeiras páginas da linha do tempo de uma execução. A releitura pede de novo a mesma quantidade de páginas
 * que a tela já mostrava, para não perder o que a pessoa abriu.
 */
export async function readTimelinePages(
  params: TimelinePagesParams,
): Promise<ApiResult<TimelinePages>> {
  const { api, workspaceId, runId } = params;
  const wanted = Math.max(1, params.pages);
  const items: TimelineEntry[] = [];
  let cursor: string | undefined;
  let nextCursor: string | null = null;
  let read = 0;
  while (read < wanted) {
    const result = await api.listTimeline({ workspaceId, runId, cursor });
    if (!result.ok) {
      return result;
    }
    items.push(...result.value.items);
    read += 1;
    nextCursor = result.value.nextCursor;
    if (nextCursor === null) {
      break;
    }
    cursor = nextCursor;
  }
  return succeeded({ items, nextCursor, pages: read });
}
