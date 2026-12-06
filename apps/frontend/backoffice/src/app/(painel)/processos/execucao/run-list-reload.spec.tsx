import { act, render, screen, waitFor } from '@testing-library/react';
import { Activity } from 'react';

import type { BoardApi } from '@/shared/api/board-api';

import { serviceServer, workspaceSession } from '../service-test-kit';
import { NO_WORKSPACE_MESSAGE } from '../use-boards-reading';
import {
  alertText,
  cardsInOrder,
  LOADING,
  leaveAndComeBack,
  RemoteRunList,
  renderList,
  retry,
  SALES_CARD,
  SUPPORT_CARD,
  sales,
  settle,
  startRemoteList,
  stopRemoteList,
  support,
} from './run-list-remote-test-kit';

describe('RunList com a API do painel, ao reler', () => {
  beforeEach(startRemoteList);
  afterEach(stopRemoteList);

  it('sem espaço de trabalho ativo, pede para escolher um, sem ler quadro nenhum', async () => {
    const { service, api } = serviceServer({ boards: [sales] });

    renderList({ api, session: workspaceSession(null) });

    expect(await alertText()).toContain(NO_WORKSPACE_MESSAGE);
    expect(service.calls).toEqual([]);
  });

  it('relê os quadros quando a pessoa troca de workspace', async () => {
    const { service, api } = serviceServer({ boards: [sales] });
    const { rerender } = render(<RemoteRunList api={api} />);
    await cardsInOrder();

    rerender(<RemoteRunList api={api} session={workspaceSession('ws-2')} />);

    expect(await alertText()).toContain(
      'Não foi possível carregar as execuções.',
    );
    expect(service.targetsOf('listBoards')).toEqual(['ws-1', 'ws-2']);
  });

  it('relê a lista quando a pessoa volta para a aba, sem trocar a tela pelo carregamento', async () => {
    const { service, api } = serviceServer({ boards: [sales] });
    renderList({ api });
    await cardsInOrder();
    service.put(support);

    await leaveAndComeBack();

    expect(screen.queryByText(LOADING)).toBeNull();
    expect(
      await screen.findByRole('link', { name: SUPPORT_CARD }),
    ).toBeTruthy();
    expect(await cardsInOrder()).toEqual([SALES_CARD, SUPPORT_CARD]);
  });

  it('mantém a lista na tela quando a releitura da volta falha', async () => {
    const { service, api } = serviceServer({ boards: [sales] });
    renderList({ api });
    await cardsInOrder();
    service.failNext({ operation: 'listBoards', kind: 'network' });

    await leaveAndComeBack();
    await settle();

    expect(await cardsInOrder()).toEqual([SALES_CARD]);
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('não pede outra leitura na volta enquanto a primeira não terminou', async () => {
    const { service, api } = serviceServer({ boards: [sales] });
    renderList({ api });

    await leaveAndComeBack();
    await cardsInOrder();
    await settle();

    expect(service.targetsOf('viewBoard')).toEqual(['board-1']);
  });

  it('descarta a resposta de uma leitura antiga que chega depois da mais nova', async () => {
    const { service, api } = serviceServer({ boards: [sales, support] });
    service.failNext({ operation: 'viewBoard', kind: 'server' });
    const waiting: (() => void)[] = [];
    let holding = false;
    const board: BoardApi = {
      ...api.board,
      listBoards: async (listing) => {
        if (holding) {
          await new Promise<void>((open) => {
            waiting.push(open);
          });
        }
        return service.board.listBoards(listing);
      },
    };
    renderList({ api: { ...api, board } });
    await alertText();
    holding = true;
    await leaveAndComeBack();
    retry();

    await act(async () => waiting[1]?.());
    expect(await cardsInOrder()).toEqual([SALES_CARD, SUPPORT_CARD]);
    service.failNext({ operation: 'viewBoard', kind: 'server' });
    await act(async () => waiting[0]?.());
    await waitFor(() => expect(service.targetsOf('viewBoard')).toHaveLength(6));
    await settle();

    expect(screen.queryByRole('alert')).toBeNull();
    expect(await cardsInOrder()).toEqual([SALES_CARD, SUPPORT_CARD]);
  });

  it('relê a lista quando a rota escondida reaparece', async () => {
    const { service, api } = serviceServer({ boards: [sales] });
    const route = (visible: boolean) => (
      <Activity mode={visible ? 'visible' : 'hidden'}>
        <RemoteRunList api={api} />
      </Activity>
    );
    const { rerender } = render(route(true));
    await cardsInOrder();
    service.put(support);
    rerender(route(false));

    rerender(route(true));

    expect(
      await screen.findByRole('link', { name: SUPPORT_CARD }),
    ).toBeTruthy();
    expect(service.targetsOf('viewBoard')).toEqual([
      'board-1',
      'board-1',
      'board-2',
    ]);
  });
});
