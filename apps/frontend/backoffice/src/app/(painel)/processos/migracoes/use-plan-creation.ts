import { useCallback, useEffect, useRef, useState } from 'react';
import type { MigrationApi } from '@/shared/api/migration-api';
import type { MigrationPlan } from '@/shared/api/migration-contract';
import type { MigrationSelection } from './migration-choice';

export type PlanCreation =
  | { readonly kind: 'creating' }
  | { readonly kind: 'failed'; readonly message: string };

export interface UsePlanCreationParams {
  readonly api: MigrationApi;
  readonly workspaceId: string;
  readonly selection: MigrationSelection;
  readonly plan: MigrationPlan | null;
  readonly onPlan: (plan: MigrationPlan) => void;
}

export interface PlanCreationControl {
  readonly creation: PlanCreation;
  readonly retry: () => void;
}

/**
 * Cria o plano da escolha quando ainda não há um. A guarda por tentativa impede o segundo `POST` que o modo estrito do
 * React faz no desenvolvimento, porque o plano não tem chave de idempotência.
 */
export function usePlanCreation(
  params: UsePlanCreationParams,
): PlanCreationControl {
  const { api, workspaceId, selection, plan, onPlan } = params;
  const [attempt, setAttempt] = useState(0);
  const [creation, setCreation] = useState<PlanCreation>({ kind: 'creating' });
  const startedFor = useRef<number | null>(null);

  useEffect(() => {
    if (plan !== null || startedFor.current === attempt) {
      return;
    }
    startedFor.current = attempt;
    setCreation({ kind: 'creating' });
    void api
      .createPlan({
        workspaceId,
        processId: selection.processId,
        fromVersion: selection.fromVersion,
        toVersion: selection.toVersion,
      })
      .then((result) => {
        if (result.ok) {
          onPlan(result.value);
          return;
        }
        setCreation({ kind: 'failed', message: result.error.message });
      });
  }, [api, workspaceId, selection, plan, onPlan, attempt]);

  const retry = useCallback(() => setAttempt((value) => value + 1), []);
  return { creation, retry };
}
