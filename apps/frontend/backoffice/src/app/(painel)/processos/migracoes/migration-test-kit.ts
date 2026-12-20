import { failed, succeeded } from '@/shared/api/api-result';
import type { MigrationApi } from '@/shared/api/migration-api';
import type { MigrationPlan } from '@/shared/api/migration-contract';

export const MIGRATION_WORKSPACE_ID = 'w-1';

/** Um plano de teste, da versão 1 para a 2, com o mapa por IDs iguais. */
export function fakePlan(
  overrides: Partial<MigrationPlan> = {},
): MigrationPlan {
  return {
    id: 'plan-1',
    processId: 'p-1',
    fromVersion: 1,
    toVersion: 2,
    nodeMap: {},
    revision: 1,
    ...overrides,
  };
}

/**
 * A API de migrações em memória: cada operação responde com sucesso por padrão, e a teste troca só a que interessa.
 */
export function fakeMigrationApi(
  overrides: Partial<MigrationApi> = {},
): MigrationApi {
  return {
    createPlan: vi.fn(() => Promise.resolve(succeeded(fakePlan()))),
    viewPlan: vi.fn(() => Promise.resolve(succeeded(fakePlan()))),
    replaceNodeMap: vi.fn(() =>
      Promise.resolve(succeeded(fakePlan({ revision: 2 }))),
    ),
    requestAnalysis: vi.fn(() => Promise.resolve(failed({ kind: 'server' }))),
    viewAnalysis: vi.fn(() => Promise.resolve(failed({ kind: 'server' }))),
    startBatch: vi.fn(() => Promise.resolve(failed({ kind: 'server' }))),
    viewBatch: vi.fn(() => Promise.resolve(failed({ kind: 'server' }))),
    cancelBatch: vi.fn(() => Promise.resolve(failed({ kind: 'server' }))),
    ...overrides,
  };
}
