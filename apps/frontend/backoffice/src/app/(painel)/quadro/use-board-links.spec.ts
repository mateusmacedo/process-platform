import { act, waitFor } from '@testing-library/react';

import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import type { Board } from './model/board';
import type { BoardSeed } from './store/board-service-test-kit';
import { cardOnScreen } from './store/command-store-test-kit';
import { renderServiceBoard } from './use-board-test-kit';

const BOARD: BoardSeed = {
  id: 'b-1',
  name: 'Vendas',
  columns: [
    {
      id: 'todo',
      name: 'A fazer',
      cards: [
        {
          id: 'a',
          title: 'Contrato',
          checklist: [{ id: 'item-1', text: 'Assinar', done: false }],
        },
        { id: 'b', title: 'Revisão' },
      ],
    },
    { id: 'done', name: 'Concluído' },
  ],
};

interface BlockersParams {
  readonly board: Board;
  readonly cardId: string;
}

function blockersOf(params: BlockersParams): readonly string[] {
  return (
    cardOnScreen({ board: params.board, cardId: params.cardId })?.blockedBy ??
    []
  );
}

interface ChildrenParams {
  readonly board: Board;
  readonly parentId: string | undefined;
}

function childTitles(params: ChildrenParams): string[] {
  const titles: string[] = [];
  for (const lane of params.board.lanes) {
    for (const card of lane.cards) {
      if (card.parentId === params.parentId) {
        titles.push(card.title);
      }
    }
  }
  return titles;
}

describe('useBoard e as dependências entre cards', () => {
  it('liga e desliga o bloqueador', async () => {
    const { hook } = await renderServiceBoard(BOARD);
    let refusal: string | undefined = 'não chamou';

    await act(async () => {
      refusal = await hook.result.current.commands.addBlocker({
        cardId: 'a',
        blockerId: 'b',
      });
    });
    expect(refusal).toBeUndefined();
    expect(
      blockersOf({ board: hook.result.current.board, cardId: 'a' }),
    ).toEqual(['b']);

    act(() => {
      hook.result.current.commands.removeBlocker({
        cardId: 'a',
        blockerId: 'b',
      });
    });

    await waitFor(() =>
      expect(
        blockersOf({ board: hook.result.current.board, cardId: 'a' }),
      ).toEqual([]),
    );
  });

  it('devolve a recusa do serviço sem mudar o quadro', async () => {
    const { hook, service } = await renderServiceBoard(BOARD);
    service.failNext({
      method: 'chooseBlocker',
      failure: {
        kind: 'conflict',
        status: 409,
        code: 'conflict',
      },
    });
    let refusal: string | undefined;

    await act(async () => {
      refusal = await hook.result.current.commands.addBlocker({
        cardId: 'a',
        blockerId: 'a',
      });
    });

    expect(refusal).toBe(BOARD_ERROR_MESSAGES.conflict);
    expect(
      blockersOf({ board: hook.result.current.board, cardId: 'a' }),
    ).toEqual([]);
  });
});

describe('useBoard e a hierarquia', () => {
  it('converte o item do checklist em card filho', async () => {
    const { hook } = await renderServiceBoard(BOARD);
    let childId: string | undefined;

    await act(async () => {
      childId = await hook.result.current.commands.convertChecklistItem({
        cardId: 'a',
        itemId: 'item-1',
      });
    });

    await waitFor(() => {
      const { board } = hook.result.current;
      expect(cardOnScreen({ board, cardId: childId ?? '' })).toMatchObject({
        title: 'Assinar',
        parentId: 'a',
      });
      expect(cardOnScreen({ board, cardId: 'a' })?.checklist ?? []).toEqual([]);
    });
  });

  it('avisa a recusa da conversão', async () => {
    const { hook, onRefused } = await renderServiceBoard(BOARD);
    let childId: string | undefined = 'não chamou';

    await act(async () => {
      childId = await hook.result.current.commands.convertChecklistItem({
        cardId: 'a',
        itemId: 'item-9',
      });
    });

    expect(childId).toBeUndefined();
    expect(onRefused).toHaveBeenCalledWith(BOARD_ERROR_MESSAGES.not_found);
  });

  it('duplica o card com os filhos e avisa a recusa', async () => {
    const { hook, onRefused } = await renderServiceBoard(BOARD);
    act(() => {
      hook.result.current.commands.setParent({ cardId: 'b', parentId: 'a' });
    });
    await waitFor(() =>
      expect(
        cardOnScreen({ board: hook.result.current.board, cardId: 'b' })
          ?.parentId,
      ).toBe('a'),
    );
    let copyId: string | undefined;

    await act(async () => {
      copyId = await hook.result.current.commands.duplicateCardTree('a');
    });

    await waitFor(() => {
      const { board } = hook.result.current;
      expect(cardOnScreen({ board, cardId: copyId ?? '' })?.title).toBe(
        'Contrato (cópia)',
      );
      expect(childTitles({ board, parentId: copyId })).toEqual(['Revisão']);
    });

    await act(async () => {
      copyId = await hook.result.current.commands.duplicateCardTree('sumiu');
    });
    expect(copyId).toBeUndefined();
    expect(onRefused).toHaveBeenCalledWith(BOARD_ERROR_MESSAGES.not_found);
  });
});
