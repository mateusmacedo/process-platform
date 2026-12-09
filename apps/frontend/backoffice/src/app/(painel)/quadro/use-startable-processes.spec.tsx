import { act, renderHook, waitFor } from '@testing-library/react';
import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { useStartableProcesses } from './use-startable-processes';

function service() {
  return fakeProcessApi([
    { id: 'p1', name: 'Atendimento', versions: [{}, { active: false }] },
    { id: 'p2', name: 'Compra', versions: [{}, {}] },
    { id: 'p3', name: 'Rascunho' },
    { id: 'p4', name: 'Sem versão ativa', versions: [{ active: false }] },
    { id: 'p5', name: 'Velho', versions: [{}], archived: true },
  ]);
}

function render(api = service()) {
  const processes = api.summaries();
  const source = { api, workspaceId: 'w-1' };
  const hook = renderHook((props) => useStartableProcesses(props), {
    initialProps: { processes, source },
  });
  return { api, source, ...hook };
}

describe('useStartableProcesses', () => {
  it('espera a leitura das versões antes de oferecer os processos', async () => {
    const { result } = render();

    expect(result.current.reading).toEqual({ kind: 'loading' });
    await waitFor(() => expect(result.current.reading.kind).toBe('ready'));
  });

  it('oferece cada processo publicado na última versão ativa e lê só as versões dos publicados em uso', async () => {
    const { api, result } = render();

    await waitFor(() => expect(result.current.reading.kind).toBe('ready'));

    expect(result.current.reading).toEqual({
      kind: 'ready',
      processes: [
        { definitionId: 'p1', version: 1, name: 'Atendimento' },
        { definitionId: 'p2', version: 2, name: 'Compra' },
      ],
    });
    expect(api.calls.filter((call) => call.startsWith('listVersions'))).toEqual(
      ['listVersions:p1', 'listVersions:p2', 'listVersions:p4'],
    );
  });

  it('não chama o serviço quando não há processo publicado', async () => {
    const api = fakeProcessApi([{ id: 'p1', name: 'Rascunho' }]);
    const { result } = render(api);

    await waitFor(() => expect(result.current.reading.kind).toBe('ready'));

    expect(result.current.reading).toEqual({ kind: 'ready', processes: [] });
    expect(api.calls).toEqual([]);
  });

  it('falha inteira quando uma leitura falha e lê de novo quando a pessoa pede', async () => {
    const api = service();
    api.failNext('listVersions', failed({ kind: 'network' }));
    const { result } = render(api);

    await waitFor(() => expect(result.current.reading.kind).toBe('failed'));
    expect(result.current.reading).toMatchObject({
      message: expect.stringContaining(
        'Não foi possível falar com o servidor.',
      ),
    });
    act(() => result.current.retry());

    await waitFor(() => expect(result.current.reading.kind).toBe('ready'));
    expect(result.current.reading).toMatchObject({
      processes: [{ definitionId: 'p1' }, { definitionId: 'p2' }],
    });
  });

  it('lê as versões de novo quando a lista de processos muda', async () => {
    const { api, result, rerender, source } = render();
    await waitFor(() => expect(result.current.reading.kind).toBe('ready'));

    await api.deactivateVersion({
      workspaceId: 'w-1',
      processId: 'p2',
      version: 2,
    });
    await api.deactivateVersion({
      workspaceId: 'w-1',
      processId: 'p2',
      version: 1,
    });
    rerender({ processes: [...api.summaries()], source });

    await waitFor(() =>
      expect(result.current.reading).toEqual({
        kind: 'ready',
        processes: [{ definitionId: 'p1', version: 1, name: 'Atendimento' }],
      }),
    );
  });
});
