import { act, renderHook, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';

import { useBatch } from './batch-use-batch';
import { fakeMigrationApi } from './migration-test-kit';
import { usePlanCreation } from './use-plan-creation';

const SELECTION = { processId: 'p-1', fromVersion: 1, toVersion: 2 };

const BATCH = {
  id: 'batch-1',
  planId: 'plan-1',
  cancelled: false,
  items: [],
  report: { done: 1, failed: 0, cancelled: 0, pending: 0, inProgress: 0 },
} as never;

function keysOf(call: unknown): string[] {
  return (call as ReturnType<typeof vi.fn>).mock.calls.map(
    ([params]) => (params as { idempotencyKey: string }).idempotencyKey,
  );
}

describe('chave da intenção nas gravações de migração', () => {
  it('repete a chave ao tentar de novo a criação do plano', async () => {
    const api = fakeMigrationApi({
      createPlan: vi.fn(() => Promise.resolve(failed({ kind: 'network' }))),
    });
    const onPlan = vi.fn();
    const { result } = renderHook(() =>
      usePlanCreation({
        api,
        workspaceId: 'w-1',
        selection: SELECTION,
        plan: null,
        onPlan,
      }),
    );
    await waitFor(() => expect(result.current.creation.kind).toBe('failed'));

    act(() => result.current.retry());
    await waitFor(() => expect(api.createPlan).toHaveBeenCalledTimes(2));

    const [first, second] = keysOf(api.createPlan);
    expect(first).toBeTruthy();
    expect(second).toBe(first);
  });

  it('repete a chave ao cancelar de novo o lote depois de uma falha', async () => {
    const api = fakeMigrationApi();
    const { result } = renderHook(() =>
      useBatch({ api, workspaceId: 'w-1', initial: BATCH }),
    );

    await act(() => result.current.cancel());
    await act(() => result.current.cancel());

    const [first, second] = keysOf(api.cancelBatch);
    expect(first).toBeTruthy();
    expect(second).toBe(first);
  });
});
