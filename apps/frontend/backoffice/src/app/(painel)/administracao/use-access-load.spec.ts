import { act, renderHook, waitFor } from '@testing-library/react';

import { type ApiResult, succeeded } from '@/shared/api/api-result';

import { useAccessLoad } from './use-access-load';

interface Pending {
  readonly resolve: (result: ApiResult<string>) => void;
}

function controlledLoad() {
  const pending: Pending[] = [];
  const load = () =>
    new Promise<ApiResult<string>>((resolve) => {
      pending.push({ resolve });
    });
  return { load, pending };
}

describe('useAccessLoad', () => {
  it('descarta a resposta de uma leitura que ficou para trás', async () => {
    const { load, pending } = controlledLoad();
    const { result } = renderHook(() => useAccessLoad(load));

    act(() => result.current.reload());
    await act(async () => pending[1].resolve(succeeded('nova')));
    await act(async () => pending[0].resolve(succeeded('antiga')));

    expect(result.current.state).toEqual({ status: 'ready', value: 'nova' });
  });

  it('troca o valor pelo que a gravação devolveu', async () => {
    const { load, pending } = controlledLoad();
    const { result } = renderHook(() => useAccessLoad(load));

    act(() => result.current.replace('gravada'));
    await act(async () => pending[0].resolve(succeeded('lida')));

    await waitFor(() =>
      expect(result.current.state).toEqual({
        status: 'ready',
        value: 'gravada',
      }),
    );
  });

  it('ignora a resposta que chega depois de a tela sair', async () => {
    const { load, pending } = controlledLoad();
    const { result, unmount } = renderHook(() => useAccessLoad(load));

    unmount();
    await act(async () => pending[0].resolve(succeeded('tarde')));

    expect(result.current.state).toEqual({ status: 'loading' });
  });
});
