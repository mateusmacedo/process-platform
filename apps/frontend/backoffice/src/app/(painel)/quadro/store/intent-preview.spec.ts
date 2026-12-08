import type { Board, BoardCard } from '../model/board';
import type { BoardIntent } from './board-intents';
import { previewIntent } from './intent-preview';
import { PREVIEW_BOARD } from './intent-preview-test-data';

interface CardAfterParams {
  readonly intent: BoardIntent;
  readonly board?: Board;
}

function cardAfter({
  intent,
  board = PREVIEW_BOARD,
}: CardAfterParams): BoardCard {
  return previewIntent({ board, intent }).lanes[0].cards[0];
}

describe('previewIntent: conteúdo do card', () => {
  it('põe a etiqueta sem repeti-la e a tira', () => {
    const added = cardAfter({
      intent: {
        kind: 'card-label',
        cardId: 'k-1',
        labelId: 'l-2',
        on: true,
      },
    });
    const repeated = cardAfter({
      intent: {
        kind: 'card-label',
        cardId: 'k-1',
        labelId: 'l-1',
        on: true,
      },
    });
    const removed = cardAfter({
      intent: {
        kind: 'card-label',
        cardId: 'k-1',
        labelId: 'l-1',
        on: false,
      },
    });

    expect(added.labelIds).toEqual(['l-1', 'l-2']);
    expect(repeated.labelIds).toEqual(['l-1']);
    expect(removed.labelIds).toEqual([]);
  });

  it('muda o prazo e mantém o cumprido', () => {
    const card = cardAfter({
      intent: { kind: 'due', cardId: 'k-1', date: '2026-12-20' },
    });

    expect(card).toMatchObject({ dueDate: '2026-12-20', dueDone: true });
  });

  it('tira o prazo e o cumprido junto', () => {
    const card = cardAfter({
      intent: { kind: 'due', cardId: 'k-1', date: null },
    });

    expect(card).toMatchObject({ dueDate: undefined, dueDone: false });
  });

  it('marca e desmarca o prazo como cumprido', () => {
    const reopened = cardAfter({
      intent: {
        kind: 'due-done',
        cardId: 'k-1',
        done: false,
      },
    });
    const done = previewIntent({
      board: PREVIEW_BOARD,
      intent: {
        kind: 'due-done',
        cardId: 'k-1',
        done: true,
      },
    }).lanes[0].cards[0];

    expect(reopened.dueDone).toBe(false);
    expect(done.dueDone).toBe(true);
  });

  it('escolhe e tira o responsável', () => {
    const chosen = cardAfter({
      intent: {
        kind: 'assignee',
        cardId: 'k-1',
        personId: 'p-2',
      },
    });
    const removed = cardAfter({
      intent: {
        kind: 'assignee',
        cardId: 'k-1',
        personId: null,
      },
    });

    expect(chosen.assigneeId).toBe('p-2');
    expect(removed.assigneeId).toBeUndefined();
  });

  it('marca só o item pedido do checklist', () => {
    const card = cardAfter({
      intent: {
        kind: 'check-item',
        cardId: 'k-1',
        itemId: 'i-2',
        done: true,
      },
    });

    expect(card.checklist).toEqual([
      { id: 'i-1', text: 'Cotar', done: false },
      { id: 'i-2', text: 'Comprar', done: true },
    ]);
  });

  it('marca o item de um card sem checklist sem inventar itens', () => {
    const board = previewIntent({
      board: PREVIEW_BOARD,
      intent: {
        kind: 'check-item',
        cardId: 'k-2',
        itemId: 'i-1',
        done: true,
      },
    });

    expect(board.lanes[0].cards[1].checklist).toEqual([]);
  });

  it('escolhe o tipo com os valores dos campos, sem os que vêm nulos', () => {
    const card = cardAfter({
      intent: {
        kind: 'set-card-type',
        cardId: 'k-1',
        typeId: 't-task',
        fields: { valor: 2, nota: null },
      },
    });

    expect(card).toMatchObject({ typeId: 't-task', fields: { valor: 2 } });
  });

  it('escolhe o tipo sem valores quando a intenção não os leva', () => {
    const card = cardAfter({
      intent: {
        kind: 'set-card-type',
        cardId: 'k-1',
        typeId: 't-task',
      },
    });

    expect(card.fields).toEqual({});
  });

  it('volta o card ao tipo padrão, sem valores', () => {
    const card = cardAfter({
      intent: {
        kind: 'set-card-type',
        cardId: 'k-1',
        typeId: null,
      },
    });

    expect(card).toMatchObject({ typeId: undefined, fields: {} });
  });

  it('muda os valores dos campos e tira o campo que vem nulo', () => {
    const card = cardAfter({
      intent: {
        kind: 'edit-card',
        cardId: 'k-1',
        fields: { valor: 5, nota: null, novo: true },
      },
    });

    expect(card.fields).toEqual({ valor: 5, novo: true });
  });

  it('muda um campo e mantém os outros valores do card', () => {
    const card = cardAfter({
      intent: {
        kind: 'edit-card',
        cardId: 'k-1',
        fields: { valor: 9 },
      },
    });

    expect(card.fields).toEqual({ valor: 9, nota: 'x' });
  });

  it('põe a primeira etiqueta no card que não tinha nenhuma', () => {
    const board = previewIntent({
      board: PREVIEW_BOARD,
      intent: {
        kind: 'card-label',
        cardId: 'k-2',
        labelId: 'l-1',
        on: true,
      },
    });

    expect(board.lanes[0].cards[1].labelIds).toEqual(['l-1']);
  });

  it('edita um card sem campos e mantém os campos quando a intenção não os leva', () => {
    const untouched = cardAfter({
      intent: {
        kind: 'edit-card',
        cardId: 'k-1',
        title: 'A4',
      },
    });
    const fromScratch = previewIntent({
      board: PREVIEW_BOARD,
      intent: {
        kind: 'edit-card',
        cardId: 'k-2',
        fields: { valor: 1 },
      },
    }).lanes[0].cards[1];

    expect(untouched.fields).toEqual({ valor: 1, nota: 'x' });
    expect(fromScratch.fields).toEqual({ valor: 1 });
  });

  it('não mexe no que não está na tela', () => {
    expect(
      previewIntent({
        board: PREVIEW_BOARD,
        intent: { kind: 'due', cardId: 'k-9', date: null },
      }),
    ).toBe(PREVIEW_BOARD);
    expect(
      previewIntent({
        board: PREVIEW_BOARD,
        intent: {
          kind: 'assignee',
          cardId: 'k-9',
          personId: 'p-1',
        },
      }),
    ).toBe(PREVIEW_BOARD);
  });
});
