import {
  act,
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';
import {
  renderWorkspace,
  SALES,
  sessionWith,
} from './board-workspace-api-test-kit';
import { cardTitles, lane } from './lane-screen-test-kit';
import { boardOnScreen, serviceWith } from './service-screen-test-kit';

describe('BoardWorkspace com a API ligada: leitura e espaço', () => {
  afterEach(() => localStorage.clear());

  it('mostra a espera e depois os quadros e os cards que vêm do serviço', async () => {
    renderWorkspace({ service: serviceWith(SALES) });
    expect(screen.getByText('Carregando os quadros…')).toBeTruthy();

    await boardOnScreen();

    expect(
      screen.getByRole('option', { name: 'Vendas', selected: true }),
    ).toBeTruthy();
    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);
    expect(lane('Em andamento').querySelector('.badge')?.textContent).toBe(
      '1 de 1 card, coluna cheia',
    );
  });

  it('pede para escolher um espaço quando a sessão não tem workspace ativo', () => {
    renderWorkspace({
      service: serviceWith(SALES),
      session: sessionWith({ workspaceId: null }),
    });

    expect(
      screen.getByText('Escolha um espaço de trabalho para ver os quadros.'),
    ).toBeTruthy();
  });

  it('mostra o erro da leitura da lista com o texto do code e lê de novo', async () => {
    const service = serviceWith(SALES);
    service.failNext({
      method: 'listBoards',
      failure: {
        kind: 'server',
        status: 502,
        code: 'board_unavailable',
      },
    });
    renderWorkspace({ service });

    expect(
      await screen.findByText('Não foi possível carregar os quadros.'),
    ).toBeTruthy();
    expect(
      screen.getByText(BOARD_ERROR_MESSAGES.board_unavailable),
    ).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    await boardOnScreen();

    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);
  });

  it('mostra o erro da leitura do quadro e lê de novo; na volta para a aba, relê o quadro', async () => {
    const service = serviceWith(SALES);
    service.failNext({
      method: 'viewBoard',
      failure: {
        kind: 'server',
        status: 502,
        code: 'board_unavailable',
      },
    });
    renderWorkspace({ service });
    expect(
      await screen.findByText('Não foi possível carregar o quadro.'),
    ).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    await boardOnScreen();
    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);

    service.editElsewhere({ cardId: 'x', title: 'Contrato revisto' });
    act(() => {
      window.dispatchEvent(new Event('blur'));
      window.dispatchEvent(new Event('focus'));
    });

    await waitFor(() =>
      expect(cardTitles('A fazer')).toEqual(['Contrato revisto', 'Proposta']),
    );
  });

  it('no espaço sem quadros, oferece criar e abre o quadro criado', async () => {
    renderWorkspace({ service: serviceWith() });
    expect(await screen.findByText('Nenhum quadro neste espaço.')).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Criar quadro' }));
    const dialog = await screen.findByRole('dialog', { name: 'Novo quadro' });
    fireEvent.change(within(dialog).getByLabelText('Nome do quadro'), {
      target: { value: 'Compras' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Criar' }));
    await boardOnScreen();

    expect(
      screen.getByRole('option', { name: 'Compras', selected: true }),
    ).toBeTruthy();
    expect(screen.queryByText('Nenhum quadro neste espaço.')).toBeNull();
  });

  it('no espaço sem quadros, não oferece criar a quem não tem boards:create', async () => {
    renderWorkspace({
      service: serviceWith(),
      session: sessionWith({ permissions: ['boards:read'] }),
    });

    expect(await screen.findByText('Nenhum quadro neste espaço.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Criar quadro' })).toBeNull();
  });
});
