import { act } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import type { BoardCardType } from './model/board';
import { cardTypesOf } from './model/card-types';
import type { BoardSeed } from './store/board-service-test-kit';
import { cardOnScreen } from './store/command-store-test-kit';
import {
  renderServiceBoard,
  type ServiceBoardHook,
  settle,
} from './use-board-test-kit';

const BOARD: BoardSeed = {
  id: 'b-1',
  name: 'Compras',
  columns: [
    { id: 'todo', name: 'A fazer', cards: [{ id: 'a', title: 'Notebooks' }] },
  ],
};

interface CreateTypeParams {
  readonly opened: ServiceBoardHook;
  readonly name: string;
  readonly color: BoardCardType['color'];
}

async function createType(
  params: CreateTypeParams,
): Promise<string | undefined> {
  let typeId: string | undefined;
  await act(async () => {
    typeId = await params.opened.hook.result.current.commands.createCardType({
      name: params.name,
      color: params.color,
    });
  });
  return typeId;
}

describe('useBoard e os tipos de card', () => {
  it('cria o tipo, põe no card, renomeia e não exclui enquanto está em uso', async () => {
    const opened = await renderServiceBoard(BOARD);
    const { hook, onRefused } = opened;

    const typeId = await createType({
      opened,
      name: 'Pedido',
      color: 'primary',
    });
    expect(typeId).toBeDefined();
    act(() => {
      hook.result.current.commands.setCardType({ cardId: 'a', typeId });
      hook.result.current.commands.updateCardType({
        typeId: typeId ?? '',
        patch: { name: 'Pedido de compra' },
      });
    });
    await settle();
    act(() => {
      hook.result.current.commands.removeCardType(typeId ?? '');
    });
    await settle();

    const { board } = hook.result.current;
    expect(cardTypesOf(board)).toEqual([
      {
        id: typeId,
        name: 'Pedido de compra',
        color: 'primary',
        fields: [],
        cardCount: 1,
      },
    ]);
    expect(cardOnScreen(board, 'a')?.typeId).toBe(typeId);
    expect(onRefused).toHaveBeenCalledWith(
      BOARD_ERROR_MESSAGES.card_type_in_use,
    );
  });

  it('não cria o tipo que o serviço recusa', async () => {
    const opened = await renderServiceBoard(BOARD);
    await createType({ opened, name: 'Pedido', color: 'info' });
    opened.service.failNext('addCardType', {
      kind: 'conflict',
      status: 409,
      code: 'conflict',
    });

    const refused = await createType({ opened, name: 'pedido', color: 'info' });
    await settle();

    expect(refused).toBeUndefined();
    expect(cardTypesOf(opened.hook.result.current.board)).toHaveLength(1);
    expect(opened.onRefused).toHaveBeenCalledWith(
      BOARD_ERROR_MESSAGES.conflict,
    );
  });

  it('exclui o tipo que nenhum card usa', async () => {
    const opened = await renderServiceBoard(BOARD);
    const typeId = await createType({ opened, name: 'Pedido', color: 'info' });

    act(() => {
      opened.hook.result.current.commands.removeCardType(typeId ?? '');
    });
    await settle();

    expect(cardTypesOf(opened.hook.result.current.board)).toEqual([]);
  });

  it('troca só a cor do tipo, sem mexer no nome', async () => {
    const opened = await renderServiceBoard(BOARD);
    const typeId = await createType({
      opened,
      name: 'Pedido',
      color: 'primary',
    });

    act(() => {
      opened.hook.result.current.commands.updateCardType({
        typeId: typeId ?? '',
        patch: { color: 'danger' },
      });
    });
    await settle();

    expect(cardTypesOf(opened.hook.result.current.board)).toEqual([
      { id: typeId, name: 'Pedido', color: 'danger', fields: [], cardCount: 0 },
    ]);
  });
});
