import { screen } from '@testing-library/react';

import { BOARD_STORAGE_KEY } from '@/shared/board/storage-keys';

import { serviceServer } from '../service-test-kit';
import {
  alertText,
  cardsInOrder,
  LOADING,
  renderList,
  retry,
  SALES_CARD,
  SUPPORT_CARD,
  sales,
  startRemoteList,
  stopRemoteList,
  support,
} from './run-list-remote-test-kit';

describe('RunList com a API do painel', () => {
  beforeEach(startRemoteList);
  afterEach(stopRemoteList);

  it('mostra o carregamento e, depois, as execuções lidas dos quadros do workspace ativo', async () => {
    const { service, api } = serviceServer({ boards: [sales, support] });

    renderList({ api });

    expect(screen.getByText(LOADING)).toBeTruthy();
    expect(await cardsInOrder()).toEqual([SALES_CARD, SUPPORT_CARD]);
    expect(service.targetsOf('listBoards')).toEqual(['ws-1']);
    expect(service.targetsOf('viewBoard')).toEqual(['board-1', 'board-2']);
    expect(screen.queryByText(LOADING)).toBeNull();
  });

  it('lê da API, e não do que o navegador guarda', async () => {
    window.localStorage.setItem(BOARD_STORAGE_KEY, '{');

    renderList({ api: serviceServer({ boards: [sales] }).api });

    expect(await cardsInOrder()).toEqual([SALES_CARD]);
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('leva ao card no quadro dele e ao diagrama da execução', async () => {
    renderList({ api: serviceServer({ boards: [support] }).api });
    await cardsInOrder();

    expect(
      screen.getByRole('link', { name: SUPPORT_CARD }).getAttribute('href'),
    ).toBe('/quadro?quadro=board-2&card=QD-9');
    expect(
      screen
        .getByRole('link', { name: `Ver diagrama de ${SUPPORT_CARD}` })
        .getAttribute('href'),
    ).toBe('/processos/execucao?ref=board-2:card-9');
  });

  it('sem execução em andamento no servidor, orienta e leva ao quadro', async () => {
    renderList({ api: serviceServer({ boards: [] }).api });

    expect(
      await screen.findByText('Nenhuma execução em andamento.'),
    ).toBeTruthy();
    expect(
      screen
        .getByRole('link', { name: 'Ir para o quadro' })
        .getAttribute('href'),
    ).toBe('/quadro');
  });

  it('quando a leitura falha, mostra o motivo e lê de novo ao tentar', async () => {
    const { service, api } = serviceServer({ boards: [sales] });
    service.failNext({ operation: 'listBoards', kind: 'network' });
    renderList({ api });
    expect(await alertText()).toContain(
      'Não foi possível carregar as execuções.',
    );
    expect(await alertText()).toContain(
      'Não foi possível falar com o servidor',
    );
    expect(screen.queryByRole('table')).toBeNull();

    retry();

    expect(screen.getByText(LOADING)).toBeTruthy();
    expect(await cardsInOrder()).toEqual([SALES_CARD]);
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('quando um quadro falha, mostra os outros e avisa que a lista pode estar incompleta', async () => {
    const { service, api } = serviceServer({ boards: [sales, support] });
    service.failNext({ operation: 'viewBoard', kind: 'server' });

    renderList({ api });

    expect(await alertText()).toContain(
      'Não foi possível ler o quadro Vendas. A lista pode estar incompleta.',
    );
    expect(await cardsInOrder()).toEqual([SUPPORT_CARD]);
  });

  it('completa a lista ao tentar de novo depois da falha de um quadro', async () => {
    const { service, api } = serviceServer({ boards: [sales, support] });
    service.failNext({ operation: 'viewBoard', kind: 'server' });
    renderList({ api });
    await alertText();

    retry();

    expect(await cardsInOrder()).toEqual([SALES_CARD, SUPPORT_CARD]);
    expect(screen.queryByRole('alert')).toBeNull();
  });
});
