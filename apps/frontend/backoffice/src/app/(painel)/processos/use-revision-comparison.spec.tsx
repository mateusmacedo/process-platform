import { act, renderHook, waitFor } from '@testing-library/react';

import { succeeded } from '@/shared/api/api-result';
import type { ProcessApi } from '@/shared/api/process-api';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import type { RevisionComparison } from '@/shared/api/process-contract';

import { useRevisionComparison } from './use-revision-comparison';

const WORKSPACE_ID = 'w-1';

function comparisonOf(added: string): RevisionComparison {
  return {
    from: '1',
    to: 'draft',
    nodes: { added: [added], removed: [], changed: [] },
    edges: { added: [], removed: [], changed: [] },
  };
}

describe('useRevisionComparison', () => {
  it('compara pelo serviço e lê os dois desenhos para dar nome ao que mudou', async () => {
    const api = fakeProcessApi([{ name: 'Compras', versions: [{}] }]);
    const source = { api, workspaceId: WORKSPACE_ID };
    const { result } = renderHook(() =>
      useRevisionComparison({ source, processId: 'p-1' }),
    );

    expect(result.current.reading).toEqual({ kind: 'idle' });
    await act(async () => {
      await result.current.compare({ from: '1', to: 'draft' });
    });

    expect(result.current.reading.kind).toBe('ready');
    expect(api.calls).toEqual(
      expect.arrayContaining([
        'compareRevisions',
        'readVersion:p-1@1',
        'readDraft:p-1',
      ]),
    );
  });

  it('segue sem os nomes quando um dos desenhos não pôde ser lido', async () => {
    const api = fakeProcessApi([{ name: 'Compras', versions: [{}] }]);
    api.respondComparison(() => comparisonOf('n-1'));
    api.failNext('readDraft', {
      ok: false,
      error: { kind: 'network', message: 'x' },
    });
    const source = { api, workspaceId: WORKSPACE_ID };
    const { result } = renderHook(() =>
      useRevisionComparison({ source, processId: 'p-1' }),
    );

    await act(async () => {
      await result.current.compare({ from: '1', to: 'draft' });
    });

    expect(result.current.reading).toMatchObject({
      kind: 'ready',
      view: { blocks: [{ nodeId: 'n-1', name: 'n-1' }] },
    });
  });

  it('descarta a resposta de uma comparação que já foi superada ou limpa', async () => {
    const base = fakeProcessApi([{ name: 'Compras', versions: [{}, {}] }]);
    const resolvers: Array<() => void> = [];
    const api: ProcessApi = {
      ...base,
      compareRevisions: ({ from }) =>
        new Promise((done) => {
          resolvers.push(() => done(succeeded(comparisonOf(`n-${from}`))));
        }),
    };
    const source = { api, workspaceId: WORKSPACE_ID };
    const { result } = renderHook(() =>
      useRevisionComparison({ source, processId: 'p-1' }),
    );

    act(() => {
      void result.current.compare({ from: '1', to: 'draft' });
    });
    act(() => {
      void result.current.compare({ from: '2', to: 'draft' });
    });
    await waitFor(() => expect(resolvers).toHaveLength(2));
    await act(async () => {
      resolvers[1]?.();
      await Promise.resolve();
    });
    await waitFor(() => expect(result.current.reading.kind).toBe('ready'));
    await act(async () => {
      resolvers[0]?.();
      await Promise.resolve();
    });

    expect(result.current.reading).toMatchObject({
      view: { blocks: [{ nodeId: 'n-2' }] },
    });
    act(() => result.current.reset());
    expect(result.current.reading).toEqual({ kind: 'idle' });
  });

  it('não faz nada sem API', async () => {
    const { result } = renderHook(() =>
      useRevisionComparison({ source: null, processId: 'p-1' }),
    );

    await act(async () => {
      await result.current.compare({ from: '1', to: 'draft' });
    });

    expect(result.current.reading).toEqual({ kind: 'idle' });
  });
});
