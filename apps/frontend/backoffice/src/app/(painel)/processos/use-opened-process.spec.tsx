import { act, renderHook, waitFor } from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';

import {
  type UseOpenedProcessParams,
  useOpenedProcess,
} from './use-opened-process';

const WORKSPACE_ID = 'w-1';

function setup() {
  const api = fakeProcessApi([
    { name: 'Compras', versions: [{}] },
    { name: 'Vendas' },
  ]);
  const summaries = api.summaries();
  const params: UseOpenedProcessParams = {
    source: { api, workspaceId: WORKSPACE_ID },
    active: summaries[0],
    live: summaries,
    generation: 0,
    onConflict: vi.fn(),
    onSaved: vi.fn(),
  };
  return { api, params, summaries };
}

describe('useOpenedProcess', () => {
  it('não abre nada sem processo aberto ou sem API', () => {
    const { params } = setup();

    const withoutProcess = renderHook(() =>
      useOpenedProcess({ ...params, active: undefined }),
    );
    const withoutSource = renderHook(() =>
      useOpenedProcess({ ...params, source: null }),
    );

    expect(withoutProcess.result.current.opened).toEqual({ kind: 'none' });
    expect(withoutSource.result.current.opened).toEqual({ kind: 'none' });
  });

  it('mostra a espera e abre com o que o serviço tem do processo', async () => {
    const { params } = setup();

    const { result } = renderHook(() => useOpenedProcess(params));

    expect(result.current.opened).toEqual({ kind: 'loading' });
    await waitFor(() => expect(result.current.opened.kind).toBe('ready'));
    expect(result.current.opened).toMatchObject({
      latest: { version: 1 },
    });
  });

  it('abre de novo, com o que está gravado, quando a geração muda', async () => {
    const { api, params } = setup();
    const { result, rerender } = renderHook(
      (props: UseOpenedProcessParams) => useOpenedProcess(props),
      { initialProps: params },
    );
    await waitFor(() => expect(result.current.opened.kind).toBe('ready'));
    const reads = api.calls.filter((call) => call === 'readDraft:p-1').length;

    rerender({ ...params, generation: 1 });

    await waitFor(() =>
      expect(api.calls.filter((call) => call === 'readDraft:p-1')).toHaveLength(
        reads + 1,
      ),
    );
    await waitFor(() => expect(result.current.opened.kind).toBe('ready'));
  });

  it('não abre de novo quando só o catálogo é relido', async () => {
    const { api, params, summaries } = setup();
    const { result, rerender } = renderHook(
      (props: UseOpenedProcessParams) => useOpenedProcess(props),
      { initialProps: params },
    );
    await waitFor(() => expect(result.current.opened.kind).toBe('ready'));

    rerender({
      ...params,
      active: { ...summaries[0], updatedAt: '2026-12-02T10:00:00.000Z' },
      live: [...summaries],
    });

    expect(api.calls.filter((call) => call === 'readDraft:p-1')).toHaveLength(
      1,
    );
  });

  it('mostra a falha da abertura e abre de novo quando a pessoa tenta outra vez', async () => {
    const { api, params } = setup();
    api.failNext('readDraft', failed({ kind: 'network' }));
    const { result } = renderHook(() => useOpenedProcess(params));
    await waitFor(() => expect(result.current.opened.kind).toBe('failed'));

    act(() => result.current.retry());

    await waitFor(() => expect(result.current.opened.kind).toBe('ready'));
  });

  it('passa a última versão publicada para a que acabou de sair', async () => {
    const { params } = setup();
    const { result } = renderHook(() => useOpenedProcess(params));
    await waitFor(() => expect(result.current.opened.kind).toBe('ready'));

    act(() =>
      result.current.markPublished({
        version: 2,
        sourceRevision: 'r-9',
        documentText: 'texto',
      }),
    );

    expect(result.current.opened).toMatchObject({
      latest: { version: 2, sourceRevision: 'r-9' },
    });
  });

  it('ignora a publicação marcada quando não há processo aberto', () => {
    const { params } = setup();
    const { result } = renderHook(() =>
      useOpenedProcess({ ...params, active: undefined }),
    );

    act(() =>
      result.current.markPublished({
        version: 2,
        sourceRevision: 'r-9',
        documentText: 'texto',
      }),
    );

    expect(result.current.opened).toEqual({ kind: 'none' });
  });
});
