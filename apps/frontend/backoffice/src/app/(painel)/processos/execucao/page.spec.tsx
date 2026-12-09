import { render, screen } from '@testing-library/react';

import { ServiceProviders, serviceServer } from '../service-test-kit';
import ProcessRunsPage, { metadata } from './page';
import { startRemoteList, stopRemoteList } from './run-list-remote-test-kit';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(window.location.search),
}));

function openAddress(search: string): void {
  window.history.replaceState(null, '', `/processos/execucao${search}`);
}

/** A página sobre o serviço `board` simulado, sem nenhum quadro. */
function renderPage(): void {
  render(
    <ServiceProviders api={serviceServer({ boards: [] }).api}>
      <ProcessRunsPage />
    </ServiceProviders>,
  );
}

describe('ProcessRunsPage', () => {
  beforeEach(startRemoteList);

  afterEach(() => {
    openAddress('');
    stopRemoteList();
  });

  it('dá à aba o título da página', () => {
    expect(metadata.title).toBe('Execuções');
  });

  it('sem execução indicada no endereço, mostra o cabeçalho da lista e a lista', async () => {
    openAddress('');

    renderPage();

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Execuções' }),
    ).toBeTruthy();
    expect(
      await screen.findByText('Nenhuma execução em andamento.'),
    ).toBeTruthy();
  });

  it('com a execução indicada no endereço, mostra o cabeçalho do diagrama e a volta para a lista', async () => {
    openAddress('?ref=board-1:card-1');

    renderPage();

    expect(
      await screen.findByRole('heading', {
        level: 1,
        name: 'Execução do processo',
      }),
    ).toBeTruthy();
    const all = screen.getByRole('link', { name: 'Todas as execuções' });
    expect(all.getAttribute('href')).toBe('/processos/execucao');
    expect(await screen.findByRole('alert')).toBeTruthy();
  });
});
