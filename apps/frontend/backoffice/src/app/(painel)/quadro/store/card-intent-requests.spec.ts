import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  boardWithTodo,
  cardOnScreen,
  idsIn,
  laneOf,
  loadedStore,
  methodsSince,
} from './command-store-test-kit';

describe('sendCardChangeIntent: conteúdo do card', () => {
  it('escolhe o tipo com os valores dos campos', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'set-card-type',
      cardId: 'k-a',
      typeId: 't-order',
      fields: { valor: 10 },
    });

    expect(outcome).toEqual({ kind: 'done', createdId: undefined });
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' }),
    ).toMatchObject({
      typeId: 't-order',
      fields: { valor: 10 },
    });
  });

  it('escolhe o tipo que não tem campos', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'set-card-type',
      cardId: 'k-a',
      typeId: 't-task',
    });

    expect(outcome.kind).toBe('done');
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' }),
    ).toMatchObject({
      typeId: 't-task',
      fields: {},
    });
  });

  it('recusa o tipo com campo obrigatório sem valor, leva os campos no desfecho e tira o tipo da tela', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'set-card-type',
      cardId: 'k-a',
      typeId: 't-order',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: `${BOARD_ERROR_MESSAGES.invalid_card_fields} valor: campo obrigatório.`,
      fields: [{ name: 'valor', message: 'campo obrigatório' }],
    });
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.typeId,
    ).toBeUndefined();
  });

  it('volta o card ao tipo padrão, sem os valores', async () => {
    const { store } = await loadedStore();
    await store.send({
      kind: 'set-card-type',
      cardId: 'k-a',
      typeId: 't-order',
      fields: { valor: 10 },
    });

    await store.send({ kind: 'set-card-type', cardId: 'k-a', typeId: null });

    const card = cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' });
    expect(card?.typeId).toBeUndefined();
    expect(card?.fields).toEqual({});
  });

  it('põe e tira a etiqueta do card', async () => {
    const { store } = await loadedStore();

    await store.send({
      kind: 'card-label',
      cardId: 'k-a',
      labelId: 'l-1',
      on: true,
    });
    await store.send({
      kind: 'card-label',
      cardId: 'k-a',
      labelId: 'l-2',
      on: true,
    });
    const both = cardOnScreen({
      board: store.snapshot().board,
      cardId: 'k-a',
    })?.labelIds;
    await store.send({
      kind: 'card-label',
      cardId: 'k-a',
      labelId: 'l-1',
      on: false,
    });

    expect(both).toEqual(['l-1', 'l-2']);
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.labelIds,
    ).toEqual(['l-2']);
  });

  it('recusa a etiqueta que não está no catálogo e a tira da tela', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'card-label',
      cardId: 'k-a',
      labelId: 'l-9',
      on: true,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })
        ?.labelIds ?? [],
    ).toEqual([]);
  });

  it('escolhe o prazo, marca como cumprido e, ao tirar o prazo, desmarca', async () => {
    const { store } = await loadedStore();

    await store.send({ kind: 'due', cardId: 'k-a', date: '2026-12-10' });
    await store.send({ kind: 'due-done', cardId: 'k-a', done: true });
    const done = cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' });
    await store.send({ kind: 'due', cardId: 'k-a', date: null });

    expect(done).toMatchObject({ dueDate: '2026-12-10', dueDone: true });
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' }),
    ).toMatchObject({
      dueDate: undefined,
      dueDone: false,
    });
  });

  it('escolhe e tira o responsável', async () => {
    const { service, store } = await loadedStore();
    service.seedMembers([{ personId: 'p-2', name: 'Bia' }]);

    await store.send({ kind: 'assignee', cardId: 'k-a', personId: 'p-2' });
    const assigned = cardOnScreen({
      board: store.snapshot().board,
      cardId: 'k-a',
    })?.assigneeId;
    await store.send({ kind: 'assignee', cardId: 'k-a', personId: null });

    expect(assigned).toBe('p-2');
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })
        ?.assigneeId,
    ).toBeUndefined();
  });

  it('recusa o responsável que não é membro do espaço e o tira da tela', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'assignee',
      cardId: 'k-a',
      personId: 'p-9',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.invalid_input,
    });
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })
        ?.assigneeId,
    ).toBeUndefined();
  });

  it('acrescenta, marca e remove o item do checklist', async () => {
    const { store } = await loadedStore();

    await store.send({
      kind: 'add-checklist-item',
      cardId: 'k-a',
      text: 'Cotar',
    });
    const itemId = cardOnScreen({
      board: store.snapshot().board,
      cardId: 'k-a',
    })?.checklist?.[0].id as string;
    await store.send({
      kind: 'check-item',
      cardId: 'k-a',
      itemId,
      done: true,
    });
    const checked = cardOnScreen({
      board: store.snapshot().board,
      cardId: 'k-a',
    })?.checklist;
    await store.send({ kind: 'remove-checklist-item', cardId: 'k-a', itemId });

    expect(checked).toEqual([{ id: itemId, text: 'Cotar', done: true }]);
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.checklist,
    ).toEqual([]);
  });

  it('recusa marcar o item que não está no checklist', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'check-item',
      cardId: 'k-a',
      itemId: 'i-9',
      done: true,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
  });

  it('converte o item em card filho no fim da coluna do pai e relê o pai com a contagem', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        {
          id: 'k-a',
          title: 'Papel',
          checklist: [{ id: 'i-1', text: 'Cotar', done: false }],
        },
        { id: 'k-b', title: 'Toner' },
      ]),
    );
    const before = service.calls.length;

    const outcome = await store.send({
      kind: 'convert-checklist-item',
      cardId: 'k-a',
      itemId: 'i-1',
    });

    const childId = outcome.kind === 'done' ? outcome.createdId : undefined;
    const board = store.snapshot().board;
    expect(childId).toBeDefined();
    expect(idsIn({ board, laneId: 'todo' })).toEqual(['k-a', 'k-b', childId]);
    expect(cardOnScreen({ board, cardId: childId as string })).toMatchObject({
      title: 'Cotar',
      parentId: 'k-a',
    });
    expect(cardOnScreen({ board, cardId: 'k-a' })).toMatchObject({
      checklist: [],
      children: { total: 1, done: 0 },
    });
    expect(laneOf({ board, laneId: 'todo' })?.cardCount).toBe(3);
    expect(methodsSince({ service, after: before })).toEqual([
      'convertChecklistItem',
      'viewCard',
    ]);
  });
});
