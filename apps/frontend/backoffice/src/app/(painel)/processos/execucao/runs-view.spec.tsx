import { screen, waitFor } from '@testing-library/react';

import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { fakeRun, fakeRunApi } from '@/shared/api/run-api-fake';
import { runDiagramHref } from '@/shared/process/run-links';

import ProcessRunsPage, { metadata } from './page';
import { renderRunScreen } from './run-screen-test-kit';
import { RunsView } from './runs-view';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(window.location.search),
}));

function openAddress(search: string): void {
  window.history.replaceState(null, '', `/processos/execucao${search}`);
}

describe('RunsView', () => {
  afterEach(() => openAddress(''));

  it('dá à aba o título da página', () => {
    expect(metadata.title).toBe('Execuções');
  });

  it('sem execução no endereço, mostra o título da lista e as execuções', async () => {
    openAddress('');

    renderRunScreen({
      runs: fakeRunApi([fakeRun()]),
      children: <ProcessRunsPage />,
    });

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Execuções' }),
    ).toBeTruthy();
    expect(await screen.findByRole('table')).toBeTruthy();
  });

  it('com a execução migrada, mostra a versão da origem e leva às duas execuções', async () => {
    openAddress('?run=run-x');
    const runs = fakeRunApi([
      fakeRun({ runId: 'run-x', migratedFrom: 'run-0', migratedTo: 'run-2' }),
      fakeRun({ runId: 'run-0', processVersion: 2 }),
    ]);

    const processes = fakeProcessApi([
      { id: 'p-1', name: 'Compras', versions: [{ document: {} }] },
    ]);

    renderRunScreen({ runs, processes, children: <RunsView /> });

    const from = await screen.findByRole('link', {
      name: 'Migrada da versão 2',
    });
    const to = screen.getByRole('link', {
      name: 'Migrada para outra execução',
    });
    expect(from.getAttribute('href')).toBe(
      `${runDiagramHref('run-0')}&espaco=w-1`,
    );
    expect(to.getAttribute('href')).toBe(
      `${runDiagramHref('run-2')}&espaco=w-1`,
    );
    expect(screen.queryByRole('link', { name: 'Execução mãe' })).toBeNull();
  });

  it('com a execução no endereço, mostra o diagrama dela e o caminho de volta para a lista', async () => {
    openAddress('?run=run-x');

    renderRunScreen({ children: <RunsView /> });

    expect(
      await screen.findByRole('heading', {
        level: 1,
        name: 'Execução do processo',
      }),
    ).toBeTruthy();
    const back = screen.getByRole('link', { name: 'Todas as execuções' });
    expect(back.getAttribute('href')).toBe('/processos/execucao?espaco=w-1');
    await waitFor(() =>
      expect(
        screen.getByText(
          'Esta execução não está no espaço, ou o início dela ainda não chegou.',
        ),
      ).toBeTruthy(),
    );
  });
});
