import { act, renderHook, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { panelNodeTypes } from './block-catalog-test-kit';
import { useBlockCatalogReading } from './use-block-catalog';

const WORKSPACE_ID = 'w-1';

describe('useBlockCatalogReading', () => {
  it('lê o catálogo de nós do serviço e oferece os blocos dele', async () => {
    const api = fakeProcessApi();
    api.setNodeTypes(panelNodeTypes().filter((type) => type.kind === 'task'));
    const source = { api, workspaceId: WORKSPACE_ID };

    const { result } = renderHook(() => useBlockCatalogReading(source));

    expect(result.current).toEqual({ kind: 'loading' });
    await waitFor(() => expect(result.current.kind).toBe('ready'));
    expect(
      result.current.kind === 'ready' &&
        result.current.specs.map((spec) => spec.kind),
    ).toEqual(['task']);
    expect(api.calls).toEqual(['listNodeTypes']);
  });

  it('mostra a falha e lê de novo quando a pessoa tenta outra vez', async () => {
    const api = fakeProcessApi();
    api.setNodeTypes(panelNodeTypes());
    api.failNext('listNodeTypes', failed({ kind: 'timeout' }));
    const source = { api, workspaceId: WORKSPACE_ID };
    const { result } = renderHook(() => useBlockCatalogReading(source));

    await waitFor(() => expect(result.current.kind).toBe('failed'));
    expect(result.current).toMatchObject({
      message: 'O servidor demorou demais para responder. Tente de novo.',
    });
    act(() => {
      if (result.current.kind === 'failed') {
        result.current.retry();
      }
    });

    await waitFor(() => expect(result.current.kind).toBe('ready'));
  });

  it('fica em leitura enquanto não há API', () => {
    const { result } = renderHook(() => useBlockCatalogReading(null));

    expect(result.current).toEqual({ kind: 'loading' });
  });
});
