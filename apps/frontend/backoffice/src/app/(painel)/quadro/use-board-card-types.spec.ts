import { act, renderHook } from '@testing-library/react';

import type { BoardLane } from './model/board';
import { cardTypesOf } from './model/card-types';
import {
  type UseDocumentBoardParams,
  useDocumentBoard,
} from './use-document-board';

const initialLanes: readonly BoardLane[] = [
  { id: 'todo', title: 'A fazer', cards: [{ id: 'a', title: 'Notebooks' }] },
];

function renderBoard(params: Partial<UseDocumentBoardParams> = {}) {
  return renderHook(() =>
    useDocumentBoard({
      initialLanes,
      onRefused: vi.fn(),
      author: 'Ana',
      ...params,
    }),
  );
}

describe('useDocumentBoard e os tipos de card', () => {
  it('cria o tipo, põe no card, renomeia e não exclui enquanto está em uso', async () => {
    const hook = renderBoard();

    let typeId: string | undefined;
    await act(async () => {
      typeId = await hook.result.current.commands.createCardType({
        name: 'Pedido',
        color: 'primary',
      });
    });
    expect(typeId).toBe('type-1');
    act(() => {
      hook.result.current.commands.setCardType({ cardId: 'a', typeId });
      hook.result.current.commands.updateCardType({
        typeId: 'type-1',
        patch: { name: 'Pedido de compra' },
      });
    });
    act(() => {
      hook.result.current.commands.removeCardType('type-1');
    });

    const { board } = hook.result.current;
    expect(cardTypesOf(board)).toEqual([
      { id: 'type-1', name: 'Pedido de compra', color: 'primary' },
    ]);
    expect(board.lanes[0]?.cards[0]?.typeId).toBe('type-1');
  });

  it('não cria tipo com nome vazio nem repetido', async () => {
    const hook = renderBoard();

    act(() => {
      hook.result.current.commands.createCardType({
        name: 'Pedido',
        color: 'info',
      });
    });
    let refused: string | undefined = 'x';
    await act(async () => {
      refused = await hook.result.current.commands.createCardType({
        name: 'pedido',
        color: 'info',
      });
    });

    expect(refused).toBeUndefined();
    expect(cardTypesOf(hook.result.current.board)).toHaveLength(1);
  });

  it('exclui o tipo que nenhum card usa', () => {
    const hook = renderBoard();

    act(() => {
      hook.result.current.commands.createCardType({
        name: 'Pedido',
        color: 'info',
      });
    });
    act(() => {
      hook.result.current.commands.removeCardType('type-1');
    });

    expect(hook.result.current.board.config.cardTypes).toBeUndefined();
  });

  it('não tem campos do tipo para gravar no quadro guardado como documento', async () => {
    const hook = renderBoard();

    const refused = await hook.result.current.commands.setCardFields({
      cardId: 'a',
      fields: { nota: 'NF-1' },
    });

    expect(refused).toEqual([]);
  });

  it('troca só a cor do tipo, sem mexer no nome', async () => {
    const hook = renderBoard();
    await act(async () => {
      await hook.result.current.commands.createCardType({
        name: 'Pedido',
        color: 'primary',
      });
    });

    act(() => {
      hook.result.current.commands.updateCardType({
        typeId: 'type-1',
        patch: { color: 'danger' },
      });
    });

    expect(cardTypesOf(hook.result.current.board)).toEqual([
      { id: 'type-1', name: 'Pedido', color: 'danger' },
    ]);
  });

  it('não tem os campos de um tipo para definir no quadro guardado como documento', async () => {
    const hook = renderBoard();

    const refusal = await hook.result.current.commands.defineCardTypeFields({
      typeId: 'type-1',
      fields: [
        { name: 'nota', title: 'Nota', type: 'string', required: false },
      ],
    });

    expect(refusal).toBeUndefined();
  });
});
