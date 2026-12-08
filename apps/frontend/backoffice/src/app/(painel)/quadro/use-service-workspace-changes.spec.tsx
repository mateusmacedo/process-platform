import { act, waitFor } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { opened } from './use-service-workspace-test-kit';

describe('useServiceWorkspace: criar e renomear', () => {
  afterEach(() => localStorage.clear());

  it('cria o quadro com o id do serviço e o abre', async () => {
    const { result } = await opened();
    let id: string | undefined;

    await act(async () => {
      id = await result.current.commands.create({
        name: ' Estoque ',
        keyPrefix: 'ES',
      });
    });

    expect(id).toBeDefined();
    expect(result.current.activeId).toBe(id);
    expect(result.current.boards.at(-1)).toEqual({ id, name: 'Estoque' });
  });

  it('não chama o serviço com nome vazio', async () => {
    const { service, result } = await opened();
    const callsBefore = service.calls.length;
    let id: string | undefined = 'não chamou';

    await act(async () => {
      id = await result.current.commands.create({
        name: '  ',
        keyPrefix: 'QD',
      });
    });

    expect(id).toBeUndefined();
    expect(service.calls).toHaveLength(callsBefore);
  });

  it('mostra a recusa da criação, com o texto do code', async () => {
    const { service, result } = await opened();
    service.failNext({
      method: 'createBoard',
      failure: {
        kind: 'server',
        status: 403,
        code: 'forbidden',
      },
    });
    let id: string | undefined = 'não chamou';

    await act(async () => {
      id = await result.current.commands.create({
        name: 'Estoque',
        keyPrefix: 'ES',
      });
    });

    expect(id).toBeUndefined();
    expect(result.current.failure).toBe(
      `Não foi possível criar o quadro Estoque. ${BOARD_ERROR_MESSAGES.forbidden}`,
    );
    act(() => result.current.dismissFailure());
    expect(result.current.failure).toBeNull();
  });

  it('renomeia o quadro na lista e no serviço', async () => {
    const { service, result } = await opened();

    await act(async () => {
      result.current.commands.rename({ boardId: 'b-1', name: ' Vendas 2026 ' });
    });

    expect(result.current.boards[0]).toEqual({
      id: 'b-1',
      name: 'Vendas 2026',
    });
    expect(service.calls.map((call) => call.method)).toContain('changeBoard');
  });

  it('não renomeia para o mesmo nome, para nome vazio nem quadro que não existe', async () => {
    const { service, result } = await opened();
    const callsBefore = service.calls.length;

    act(() => {
      result.current.commands.rename({ boardId: 'b-1', name: 'Vendas' });
      result.current.commands.rename({ boardId: 'b-1', name: '  ' });
      result.current.commands.rename({ boardId: 'sumiu', name: 'Outro' });
    });

    expect(service.calls).toHaveLength(callsBefore);
  });

  it('volta o nome antigo, com o aviso, quando o serviço recusa renomear', async () => {
    const { service, result } = await opened();
    service.failNext({
      method: 'changeBoard',
      failure: {
        kind: 'server',
        status: 403,
        code: 'forbidden',
      },
    });

    act(() => {
      result.current.commands.rename({ boardId: 'b-1', name: 'Outro' });
    });

    await waitFor(() =>
      expect(result.current.failure).toBe(
        `Não foi possível renomear o quadro Vendas. ${BOARD_ERROR_MESSAGES.forbidden}`,
      ),
    );
    expect(result.current.boards[0]).toEqual({ id: 'b-1', name: 'Vendas' });
  });
});
