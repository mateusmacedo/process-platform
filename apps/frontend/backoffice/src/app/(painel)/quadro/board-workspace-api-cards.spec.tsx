import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';
import { renderWorkspace, SALES } from './board-workspace-api-test-kit';
import { cardTitles, lane } from './lane-screen-test-kit';
import { boardOnScreen, serviceWith } from './service-screen-test-kit';

function openCard(title: string): HTMLElement {
  fireEvent.click(screen.getByRole('button', { name: title }));
  return screen.getByRole('dialog', { name: 'Detalhes do card' });
}

describe('BoardWorkspace com a API ligada: colunas e cards', () => {
  afterEach(() => localStorage.clear());

  it('lê os cards da coluna aos poucos, com "Carregar mais"', async () => {
    const service = serviceWith(SALES);
    service.setPageSize(1);
    renderWorkspace({ service });
    await boardOnScreen();
    expect(cardTitles('A fazer')).toEqual(['Contrato']);
    expect(lane('A fazer').querySelector('.badge')?.textContent).toBe(
      '2 cards',
    );

    fireEvent.click(
      screen.getByRole('button', { name: 'Carregar mais cards de A fazer' }),
    );

    await waitFor(() =>
      expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']),
    );
    expect(
      screen.queryByRole('button', { name: 'Carregar mais cards de A fazer' }),
    ).toBeNull();
  });

  it('mostra a falha da leitura da coluna e lê de novo pela coluna', async () => {
    const service = serviceWith(SALES);
    service.failNext({
      method: 'listCards',
      failure: {
        kind: 'server',
        status: 502,
        code: 'board_unavailable',
      },
    });
    renderWorkspace({ service });
    await boardOnScreen();

    const failedLane = screen
      .getAllByRole('alert')
      .find((alert) =>
        alert.textContent?.includes(BOARD_ERROR_MESSAGES.board_unavailable),
      );
    expect(failedLane).toBeTruthy();

    fireEvent.click(
      screen.getByRole('button', { name: /^Tentar de novo os cards de/ }),
    );

    await waitFor(() =>
      expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']),
    );
    expect(cardTitles('Em andamento')).toEqual(['Reunião']);
  });

  it('avisa a recusa do limite rígido com a ocupação lida de novo, mostra o card que encheu a coluna, e o card continua onde estava', async () => {
    const service = serviceWith({
      ...SALES,
      columns: [
        SALES.columns?.[0] ?? { id: 'c-1', name: 'A fazer' },
        {
          id: 'c-2',
          name: 'Em andamento',
          wip: { limit: 2, strict: true },
          cards: [{ id: 'z', title: 'Reunião' }],
        },
      ],
    });
    renderWorkspace({ service });
    await boardOnScreen();
    await service.cards.createCard({
      workspaceId: 'w-1',
      boardId: 'b-1',
      columnId: 'c-2',
      title: 'De outra pessoa',
      idempotencyKey: 'outra-pessoa',
    });
    const panel = openCard('Contrato');

    fireEvent.change(within(panel).getByLabelText('Coluna'), {
      target: { value: 'c-2' },
    });

    expect(
      await screen.findByText(
        'Em andamento está com 2 de 2 cartões. Seu cartão continua em A fazer.',
      ),
    ).toBeTruthy();
    await waitFor(() =>
      expect(cardTitles('Em andamento')).toEqual([
        'Reunião',
        'De outra pessoa',
      ]),
    );
    expect(cardTitles('A fazer')).toEqual(['Contrato', 'Proposta']);
  });

  it('cria o card pelo serviço e o mostra na coluna', async () => {
    const service = serviceWith(SALES);
    renderWorkspace({ service });
    await boardOnScreen();

    fireEvent.click(
      within(lane('A fazer')).getByRole('button', { name: 'Adicionar card' }),
    );
    const input = screen.getByRole('textbox', {
      name: 'Título do novo card em A fazer',
    });
    fireEvent.change(input, { target: { value: 'Orçamento' } });
    fireEvent.submit(input);

    await waitFor(() =>
      expect(
        screen.getByRole('status', { name: 'Avisos do quadro' }).textContent,
      ).toBe('Card Orçamento criado em A fazer.'),
    );
    expect(cardTitles('A fazer')).toEqual([
      'Contrato',
      'Proposta',
      'Orçamento',
    ]);
    expect(service.calls.map((call) => call.method)).toContain('createCard');
  });

  it('na edição com a revisão velha, mostra o card relido e avisa', async () => {
    const service = serviceWith(SALES);
    renderWorkspace({ service });
    await boardOnScreen();
    const panel = openCard('Contrato');
    service.editElsewhere({ cardId: 'x', title: 'Contrato revisto' });

    fireEvent.change(within(panel).getByLabelText('Título'), {
      target: { value: 'Contrato novo' },
    });

    expect(
      await screen.findByText(BOARD_ERROR_MESSAGES.precondition_failed),
    ).toBeTruthy();
    await waitFor(() =>
      expect(cardTitles('A fazer')).toEqual(['Contrato revisto', 'Proposta']),
    );
  });

  it('avisa a falha passageira do comando e reenvia com "Tentar de novo"', async () => {
    const service = serviceWith(SALES);
    renderWorkspace({ service });
    await boardOnScreen();
    service.failNext({
      method: 'createCard',
      failure: {
        kind: 'server',
        status: 502,
        code: 'board_unavailable',
      },
    });

    fireEvent.click(
      within(lane('A fazer')).getByRole('button', { name: 'Adicionar card' }),
    );
    const input = screen.getByRole('textbox', {
      name: 'Título do novo card em A fazer',
    });
    fireEvent.change(input, { target: { value: 'Orçamento' } });
    fireEvent.submit(input);
    expect(
      await screen.findByText(/As últimas mudanças ainda não foram gravadas/),
    ).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    await waitFor(() =>
      expect(
        screen.queryByText(/As últimas mudanças ainda não foram gravadas/),
      ).toBeNull(),
    );
    expect(cardTitles('A fazer')).toEqual([
      'Contrato',
      'Proposta',
      'Orçamento',
    ]);
  });
});
