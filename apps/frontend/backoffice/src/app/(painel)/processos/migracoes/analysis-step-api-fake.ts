import { failed } from '@/shared/api/api-result';
import type { MigrationApi } from '@/shared/api/migration-api';
import type {
  MigrationAnalysis,
  MigrationBatch,
  MigrationEntry,
  MigrationPlan,
} from '@/shared/api/migration-contract';

const UNSTUBBED_CALL = () =>
  Promise.resolve(failed({ kind: 'unexpected' as const }));

/** Um `MigrationApi` que recusa tudo, salvo o que o teste substitui; a tela nunca chama o que o teste não preparou. */
export function createMigrationApiFake(
  overrides: Partial<MigrationApi> = {},
): MigrationApi {
  return {
    createPlan: UNSTUBBED_CALL,
    viewPlan: UNSTUBBED_CALL,
    replaceNodeMap: UNSTUBBED_CALL,
    requestAnalysis: UNSTUBBED_CALL,
    viewAnalysis: UNSTUBBED_CALL,
    startBatch: UNSTUBBED_CALL,
    viewBatch: UNSTUBBED_CALL,
    cancelBatch: UNSTUBBED_CALL,
    ...overrides,
  };
}

export const PLAN_FIXTURE: MigrationPlan = {
  id: 'plan-1',
  processId: 'process-1',
  fromVersion: 1,
  toVersion: 2,
  nodeMap: { 'step-a': 'step-a' },
  revision: 3,
};

export function analysisFixture(
  entries: readonly MigrationEntry[],
  status: MigrationAnalysis['status'] = 'DONE',
): MigrationAnalysis {
  return {
    id: 'analysis-1',
    planId: PLAN_FIXTURE.id,
    status,
    entries,
    note: null,
  };
}

export function batchFixture(
  overrides: Partial<MigrationBatch> = {},
): MigrationBatch {
  return {
    id: 'batch-1',
    planId: PLAN_FIXTURE.id,
    analysisId: 'analysis-1',
    cancelled: false,
    items: [],
    report: { done: 0, failed: 0, cancelled: 0, pending: 0, inProgress: 0 },
    ...overrides,
  };
}
