import type { ProcessApi } from '@/shared/api/process-api';
import { processErrorMessage } from '@/shared/api/process-errors';

import type { ProcessPlan } from './plan';
import type { PlanOfDocument } from './run-view-http';

const UNREADABLE_VERSION = 'Não foi possível ler essa versão do processo.';

export interface VersionPlanParams {
  readonly api: ProcessApi;
  readonly workspaceId: string;
  readonly processId: string;
  readonly version: number;
  /** Como o desenho da versão vira roteiro; vem do editor de processos (ver `PlanOfDocumentProvider`). */
  readonly planOf: PlanOfDocument;
}

/** O roteiro de uma versão publicada, lida do serviço, ou o motivo de não ter saído, em PT-BR. */
export type VersionPlanReading =
  | { readonly kind: 'ready'; readonly plan: ProcessPlan }
  | { readonly kind: 'failed'; readonly message: string };

export async function readVersionPlan(
  params: VersionPlanParams,
): Promise<VersionPlanReading> {
  const { api, planOf, ...on } = params;
  const result = await api.readVersion(on);
  if (!result.ok) {
    return { kind: 'failed', message: processErrorMessage(result.error) };
  }
  const plan = planOf(result.value.document);
  return plan === null
    ? { kind: 'failed', message: UNREADABLE_VERSION }
    : { kind: 'ready', plan };
}
