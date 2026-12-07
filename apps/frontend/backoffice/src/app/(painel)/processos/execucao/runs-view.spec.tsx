import { render, screen } from '@testing-library/react';
import { renderToString } from 'react-dom/server';

import type { PanelApi } from '@/shared/api/panel-api';
import {
  deliveryRun,
  runningServiceBoard,
  testServiceBoard,
} from '@/shared/process/board-runs-test-kit';
import { serviceCard } from '@/shared/process/board-service-records';

import {
  ServiceProviders,
  serviceServer,
  stubWorkspaceMembers,
} from '../service-test-kit';
import { RunsView } from './runs-view';

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(window.location.search),
}));

function openAddress(search: string): void {
  window.history.replaceState(null, '', `/processos/execucao${search}`);
}

function pageTitle(name: string) {
  return screen.findByRole('heading', { level: 1, name });
}

interface ViewProps {
  readonly api: PanelApi;
}

/** A página com a sessão e a API do painel, como o shell a monta. */
function View({ api }: Readonly<ViewProps>) {
  return (
    <ServiceProviders api={api}>
      <RunsView />
    </ServiceProviders>
  );
}

/** A API sobre um serviço sem quadros: a lista fica vazia, e o diagrama não acha o quadro da execução. */
function emptyApi(): PanelApi {
  return serviceServer({ boards: [] }).api;
}

describe('RunsView', () => {
  beforeEach(() => {
    stubWorkspaceMembers([]);
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    openAddress('');
  });

  it('na primeira renderização, igual à do servidor, mostra o título da lista e o carregamento', () => {
    openAddress('?ref=board-1:card-1');

    const html = renderToString(<View api={emptyApi()} />);

    expect(html).toContain('Execuções');
    expect(html).toContain('Carregando…');
    expect(html).not.toContain('Execução do processo');
  });

  it('sem execução indicada no endereço, mostra a lista das execuções em andamento', async () => {
    const board = runningServiceBoard({ id: 'board-1', name: 'Vendas' });
    openAddress('');

    render(<View api={serviceServer({ boards: [board] }).api} />);

    expect(await pageTitle('Execuções')).toBeTruthy();
    expect(
      await screen.findByRole('table', { name: 'Execuções em andamento' }),
    ).toBeTruthy();
    expect(
      screen.queryByRole('link', { name: 'Todas as execuções' }),
    ).toBeNull();
  });

  it('com a referência vazia no endereço, também mostra a lista', async () => {
    openAddress('?ref=');

    render(<View api={emptyApi()} />);

    expect(await pageTitle('Execuções')).toBeTruthy();
    expect(
      await screen.findByText('Nenhuma execução em andamento.'),
    ).toBeTruthy();
  });

  it('com a execução indicada no endereço, mostra o diagrama dela e o link para a lista', async () => {
    openAddress('?ref=board-1:card-1');

    render(<View api={emptyApi()} />);

    expect(await pageTitle('Execução do processo')).toBeTruthy();
    expect(
      screen
        .getByRole('link', { name: 'Todas as execuções' })
        .getAttribute('href'),
    ).toBe('/processos/execucao');
    expect((await screen.findByRole('alert')).textContent).toContain(
      'O quadro desta execução não foi encontrado.',
    );
    expect(screen.queryByRole('table')).toBeNull();
  });

  it('troca a lista pelo diagrama quando o endereço passa a indicar uma execução, sem recarregar', async () => {
    const api = emptyApi();
    openAddress('');
    const { rerender } = render(<View api={api} />);
    await pageTitle('Execuções');
    openAddress('?ref=board-1:card-1');

    rerender(<View api={api} />);

    expect(await pageTitle('Execução do processo')).toBeTruthy();
    expect(screen.queryByText('Nenhuma execução em andamento.')).toBeNull();
  });

  it('leva o foco ao título quando a lista dá lugar ao diagrama e quando o diagrama dá lugar à lista', async () => {
    const api = emptyApi();
    openAddress('');
    const { rerender } = render(<View api={api} />);
    await pageTitle('Execuções');
    expect(document.activeElement).toBe(document.body);

    openAddress('?ref=board-1:card-1');
    rerender(<View api={api} />);
    const diagramTitle = await pageTitle('Execução do processo');
    expect(document.activeElement).toBe(diagramTitle);

    openAddress('');
    rerender(<View api={api} />);
    const listTitle = await pageTitle('Execuções');
    expect(document.activeElement).toBe(listTitle);
  });

  it('não tira o foco de onde está quando a página abre já no diagrama', async () => {
    openAddress('?ref=board-1:card-1');
    render(<View api={emptyApi()} />);

    await pageTitle('Execução do processo');

    expect(document.activeElement).toBe(document.body);
  });

  it('volta para a lista quando o endereço deixa de indicar a execução', async () => {
    const api = emptyApi();
    openAddress('?ref=board-1:card-1');
    const { rerender } = render(<View api={api} />);
    await pageTitle('Execução do processo');
    openAddress('');

    rerender(<View api={api} />);

    expect(await pageTitle('Execuções')).toBeTruthy();
    expect(
      await screen.findByText('Nenhuma execução em andamento.'),
    ).toBeTruthy();
    expect(
      screen.queryByRole('link', { name: 'Todas as execuções' }),
    ).toBeNull();
  });

  it('lê a outra execução quando o endereço troca de uma para outra', async () => {
    const board = testServiceBoard({
      id: 'board-1',
      name: 'Vendas',
      cards: [
        serviceCard({
          id: 'card-1',
          number: 1,
          title: 'Atender o pedido',
          process: deliveryRun({ name: 'Compras' }),
        }),
        serviceCard({
          id: 'card-2',
          number: 2,
          title: 'Cobrar o cliente',
          process: deliveryRun({ name: 'Vendas' }),
        }),
      ],
    });
    const api = serviceServer({ boards: [board] }).api;
    openAddress('?ref=board-1:card-1');
    const { rerender } = render(<View api={api} />);
    expect((await screen.findByRole('alert')).textContent).toContain(
      'O desenho da versão 1 de Compras não está no servidor.',
    );
    openAddress('?ref=board-1:card-2');

    rerender(<View api={api} />);

    expect((await screen.findByRole('alert')).textContent).toContain(
      'O desenho da versão 1 de Vendas não está no servidor.',
    );
  });
});
