import { act, renderHook, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';

import { useProcessVersions } from './use-process-versions';

const WORKSPACE_ID = 'w-1';

describe('useProcessVersions', () => {
  it('lê as versões do processo quando a janela abre', async () => {
    const api = fakeProcessApi([{ name: 'Compras', versions: [{}, {}] }]);
    const source = { api, workspaceId: WORKSPACE_ID };

    const { result } = renderHook(() =>
      useProcessVersions({ source, processId: 'p-1' }),
    );

    expect(result.current.reading).toEqual({ kind: 'loading' });
    await waitFor(() => expect(result.current.reading.kind).toBe('ready'));
    expect(
      result.current.reading.kind === 'ready' &&
        result.current.reading.versions.map((item) => item.number),
    ).toEqual([1, 2]);
  });

  it('mostra a falha com a mensagem do serviço e lê de novo quando a pessoa tenta outra vez', async () => {
    const api = fakeProcessApi([{ name: 'Compras', versions: [{}] }]);
    api.failNext('listVersions', failed({ kind: 'timeout' }));
    const source = { api, workspaceId: WORKSPACE_ID };
    const { result } = renderHook(() =>
      useProcessVersions({ source, processId: 'p-1' }),
    );

    await waitFor(() => expect(result.current.reading.kind).toBe('failed'));
    expect(result.current.reading).toEqual({
      kind: 'failed',
      message: 'O servidor demorou demais para responder. Tente de novo.',
    });
    act(() => result.current.retry());

    await waitFor(() => expect(result.current.reading.kind).toBe('ready'));
  });

  it('fica na espera quando não há API para ler', () => {
    const { result } = renderHook(() =>
      useProcessVersions({ source: null, processId: 'p-1' }),
    );

    expect(result.current.reading).toEqual({ kind: 'loading' });
  });

  it('desativa a versão no serviço e a marca como desativada na lista', async () => {
    const api = fakeProcessApi([{ name: 'Compras', versions: [{}, {}] }]);
    const source = { api, workspaceId: WORKSPACE_ID };
    const { result } = renderHook(() =>
      useProcessVersions({ source, processId: 'p-1' }),
    );
    await waitFor(() => expect(result.current.reading.kind).toBe('ready'));

    let refusal: string | null = 'não rodou';
    await act(async () => {
      refusal = await result.current.deactivate(1);
    });

    expect(refusal).toBeNull();
    expect(api.calls).toContain('deactivateVersion:p-1');
    expect(api.versionsOf('p-1').map((item) => item.active)).toEqual([
      false,
      true,
    ]);
    expect(
      result.current.reading.kind === 'ready' &&
        result.current.reading.versions.map((item) => item.active),
    ).toEqual([false, true]);
  });

  it('devolve o motivo da recusa e deixa a lista como estava', async () => {
    const api = fakeProcessApi([{ name: 'Compras', versions: [{}] }]);
    api.failNext('deactivateVersion', failed({ kind: 'timeout' }));
    const source = { api, workspaceId: WORKSPACE_ID };
    const { result } = renderHook(() =>
      useProcessVersions({ source, processId: 'p-1' }),
    );
    await waitFor(() => expect(result.current.reading.kind).toBe('ready'));

    let refusal: string | null = null;
    await act(async () => {
      refusal = await result.current.deactivate(1);
    });

    expect(refusal).toBe(
      'O servidor demorou demais para responder. Tente de novo.',
    );
    expect(
      result.current.reading.kind === 'ready' &&
        result.current.reading.versions.map((item) => item.active),
    ).toEqual([true]);
  });
});
