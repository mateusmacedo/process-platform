import { useEffect, useState } from 'react';
import type { ApiError } from '@/shared/api/api-result';
import type { MigrationApi } from '@/shared/api/migration-api';
import type { MigrationBatch } from '@/shared/api/migration-contract';

/** WHY: o lote avança em segundos; uma espera de 2 s mostra o progresso sem sobrecarregar o `run`. */
export const BATCH_POLL_INTERVAL_MS = 2000;

export interface UseBatchParams {
  readonly workspaceId: string;
  readonly api: MigrationApi;
  readonly initial: MigrationBatch;
}

export interface UseBatch {
  readonly batch: MigrationBatch;
  readonly error: ApiError | null;
  readonly cancelling: boolean;
  readonly cancel: () => Promise<void>;
  readonly retry: () => void;
}

/** O lote com a espera periódica enquanto houver item em fila ou em curso. */
export function useBatch(params: UseBatchParams): UseBatch {
  const { workspaceId, api, initial } = params;
  const [batch, setBatch] = useState<MigrationBatch>(initial);
  const [error, setError] = useState<ApiError | null>(null);
  const [cancelling, setCancelling] = useState(false);

  useEffect(() => {
    if (error !== null || !hasItemsInFlight(batch)) {
      return undefined;
    }
    const timer = setTimeout(() => {
      void api.viewBatch({ workspaceId, batchId: batch.id }).then((result) => {
        if (result.ok) {
          setBatch(result.value);
        } else {
          setError(result.error);
        }
      });
    }, BATCH_POLL_INTERVAL_MS);
    return () => clearTimeout(timer);
  }, [api, workspaceId, batch, error]);

  async function cancel(): Promise<void> {
    setCancelling(true);
    const result = await api.cancelBatch({ workspaceId, batchId: batch.id });
    setCancelling(false);
    if (result.ok) {
      setBatch(result.value);
    } else {
      setError(result.error);
    }
  }

  return {
    batch,
    error,
    cancelling,
    cancel,
    retry: () => setError(null),
  };
}

function hasItemsInFlight(batch: MigrationBatch): boolean {
  return batch.report.pending > 0 || batch.report.inProgress > 0;
}
