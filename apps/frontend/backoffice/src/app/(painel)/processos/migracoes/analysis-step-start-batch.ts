import { useRef, useState } from 'react';
import type { ApiError } from '@/shared/api/api-result';
import type { MigrationApi } from '@/shared/api/migration-api';
import type {
  MigrationBatch,
  MigrationPlan,
} from '@/shared/api/migration-contract';
import { type ConfirmRefusal, confirmRefusalOf } from './confirm-refusal';

export interface UseStartBatchParams {
  readonly workspaceId: string;
  readonly plan: MigrationPlan;
  readonly analysisId: string;
  readonly api: MigrationApi;
  readonly onStarted: (batch: MigrationBatch) => void;
}

export interface UseStartBatch {
  readonly submitting: boolean;
  readonly refusal: ConfirmRefusal | null;
  readonly submit: (runIds: readonly string[]) => Promise<void>;
  readonly clearRefusal: () => void;
}

/** Recusas que dizem que a tentativa acabou: a próxima confirmação usa uma chave nova. */
const FINAL_STATUSES: readonly number[] = [403, 409, 412, 422];

/**
 * WHY: a chave de idempotência é da intenção de confirmar. Falha de rede ou timeout repete com a mesma chave, para o
 * `run` não iniciar o lote duas vezes; uma recusa definitiva libera a chave para a tentativa seguinte.
 */
export function useStartBatch(params: UseStartBatchParams): UseStartBatch {
  const { workspaceId, plan, analysisId, api, onStarted } = params;
  const [submitting, setSubmitting] = useState(false);
  const [refusal, setRefusal] = useState<ConfirmRefusal | null>(null);
  const keyRef = useRef<string | null>(null);

  async function submit(runIds: readonly string[]): Promise<void> {
    if (keyRef.current === null) {
      keyRef.current = crypto.randomUUID();
    }
    setSubmitting(true);
    setRefusal(null);
    const result = await api.startBatch({
      workspaceId,
      planId: plan.id,
      analysisId,
      runIds,
      idempotencyKey: keyRef.current,
    });
    setSubmitting(false);
    if (result.ok) {
      keyRef.current = null;
      onStarted(result.value);
      return;
    }
    setRefusal(confirmRefusalOf(result.error));
    if (isFinal(result.error)) {
      keyRef.current = null;
    }
  }

  return {
    submitting,
    refusal,
    submit,
    clearRefusal: () => setRefusal(null),
  };
}

function isFinal(error: ApiError): boolean {
  return error.status !== undefined && FINAL_STATUSES.includes(error.status);
}
