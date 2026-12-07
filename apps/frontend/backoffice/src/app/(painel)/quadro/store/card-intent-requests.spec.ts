import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  boardWithTodo,
  cardOnScreen,
  idsIn,
  laneOf,
  loadedStore,
  methodsSince,
  OTHER_BOARD_SEED,
  titlesIn,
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
    expect(cardOnScreen(store.snapshot().board, 'k-a')).toMatchObject({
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
    expect(cardOnScreen(store.snapshot().board, 'k-a')).toMatchObject({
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
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.typeId).toBeUndefined();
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

    const card = cardOnScreen(store.snapshot().board, 'k-a');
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
    const both = cardOnScreen(store.snapshot().board, 'k-a')?.labelIds;
    await store.send({
      kind: 'card-label',
      cardId: 'k-a',
      labelId: 'l-1',
      on: false,
    });

    expect(both).toEqual(['l-1', 'l-2']);
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.labelIds).toEqual([
      'l-2',
    ]);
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
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.labelIds ?? []).toEqual(
      [],
    );
  });

  it('escolhe o prazo, marca como cumprido e, ao tirar o prazo, desmarca', async () => {
    const { store } = await loadedStore();

    await store.send({ kind: 'due', cardId: 'k-a', date: '2026-12-10' });
    await store.send({ kind: 'due-done', cardId: 'k-a', done: true });
    const done = cardOnScreen(store.snapshot().board, 'k-a');
    await store.send({ kind: 'due', cardId: 'k-a', date: null });

    expect(done).toMatchObject({ dueDate: '2026-12-10', dueDone: true });
    expect(cardOnScreen(store.snapshot().board, 'k-a')).toMatchObject({
      dueDate: undefined,
      dueDone: false,
    });
  });

  it('escolhe e tira o responsável', async () => {
    const { service, store } = await loadedStore();
    service.seedMembers([{ personId: 'p-2', name: 'Bia' }]);

    await store.send({ kind: 'assignee', cardId: 'k-a', personId: 'p-2' });
    const assigned = cardOnScreen(store.snapshot().board, 'k-a')?.assigneeId;
    await store.send({ kind: 'assignee', cardId: 'k-a', personId: null });

    expect(assigned).toBe('p-2');
    expect(
      cardOnScreen(store.snapshot().board, 'k-a')?.assigneeId,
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
      cardOnScreen(store.snapshot().board, 'k-a')?.assigneeId,
    ).toBeUndefined();
  });

  it('acrescenta, marca e remove o item do checklist', async () => {
    const { store } = await loadedStore();

    await store.send({
      kind: 'add-checklist-item',
      cardId: 'k-a',
      text: 'Cotar',
    });
    const itemId = cardOnScreen(store.snapshot().board, 'k-a')?.checklist?.[0]
      .id as string;
    await store.send({
      kind: 'check-item',
      cardId: 'k-a',
      itemId,
      done: true,
    });
    const checked = cardOnScreen(store.snapshot().board, 'k-a')?.checklist;
    await store.send({ kind: 'remove-checklist-item', cardId: 'k-a', itemId });

    expect(checked).toEqual([{ id: itemId, text: 'Cotar', done: true }]);
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.checklist).toEqual([]);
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
    expect(idsIn(board, 'todo')).toEqual(['k-a', 'k-b', childId]);
    expect(cardOnScreen(board, childId as string)).toMatchObject({
      title: 'Cotar',
      parentId: 'k-a',
    });
    expect(cardOnScreen(board, 'k-a')).toMatchObject({
      checklist: [],
      children: { total: 1, done: 0 },
    });
    expect(laneOf(board, 'todo')?.cardCount).toBe(3);
    expect(methodsSince(service, before)).toEqual([
      'convertChecklistItem',
      'viewCard',
    ]);
  });
});

describe('sendCardChangeIntent: posição do card', () => {
  it('liga o card ao pai e relê o pai com a contagem de filhos', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    await store.send({ kind: 'parent', cardId: 'k-a', parentId: 'k-b' });

    const board = store.snapshot().board;
    expect(cardOnScreen(board, 'k-a')?.parentId).toBe('k-b');
    expect(cardOnScreen(board, 'k-b')?.children).toEqual({ total: 1, done: 0 });
    expect(methodsSince(service, before)).toEqual(['chooseParent', 'viewCard']);
  });

  it('troca o pai e relê o pai de antes e o de agora', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Papel', parentId: 'k-b' },
        { id: 'k-b', title: 'Toner' },
        { id: 'k-c', title: 'Caneta' },
      ]),
    );
    const before = service.calls.length;

    await store.send({ kind: 'parent', cardId: 'k-a', parentId: 'k-c' });

    const board = store.snapshot().board;
    expect(cardOnScreen(board, 'k-b')?.children?.total).toBe(0);
    expect(cardOnScreen(board, 'k-c')?.children?.total).toBe(1);
    expect(methodsSince(service, before)).toEqual([
      'chooseParent',
      'viewCard',
      'viewCard',
    ]);
  });

  it('solta o card do pai e relê só o pai de antes', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Papel', parentId: 'k-b' },
        { id: 'k-b', title: 'Toner' },
      ]),
    );
    const before = service.calls.length;

    await store.send({ kind: 'parent', cardId: 'k-a', parentId: null });

    const board = store.snapshot().board;
    expect(cardOnScreen(board, 'k-a')?.parentId).toBeUndefined();
    expect(cardOnScreen(board, 'k-b')?.children?.total).toBe(0);
    expect(methodsSince(service, before)).toEqual(['chooseParent', 'viewCard']);
  });

  it('recusa tornar o card pai de si mesmo ou de um descendente', async () => {
    const { store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Papel' },
        { id: 'k-b', title: 'Toner', parentId: 'k-a' },
      ]),
    );

    const outcome = await store.send({
      kind: 'parent',
      cardId: 'k-a',
      parentId: 'k-b',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.conflict,
    });
  });

  it('põe e tira o bloqueio do card', async () => {
    const { store } = await loadedStore();

    await store.send({
      kind: 'blocker',
      cardId: 'k-a',
      blockerId: 'k-b',
      on: true,
    });
    const blocked = cardOnScreen(store.snapshot().board, 'k-a')?.blockedBy;
    await store.send({
      kind: 'blocker',
      cardId: 'k-a',
      blockerId: 'k-b',
      on: false,
    });

    expect(blocked).toEqual(['k-b']);
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.blockedBy).toEqual([]);
  });

  it('recusa o bloqueio por card que não é do quadro', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'blocker',
      cardId: 'k-a',
      blockerId: 'k-x',
      on: true,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
  });

  it('relaciona o card com o de outro quadro e desfaz a relação', async () => {
    const { service, store } = await loadedStore();
    service.seed(OTHER_BOARD_SEED);

    await store.send({
      kind: 'relation',
      cardId: 'k-a',
      relatedCardId: 'k-x',
      on: true,
    });
    const related = cardOnScreen(store.snapshot().board, 'k-a')?.relatedCardIds;
    await store.send({
      kind: 'relation',
      cardId: 'k-a',
      relatedCardId: 'k-x',
      on: false,
    });

    expect(related).toEqual(['k-x']);
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.relatedCardIds).toEqual(
      [],
    );
  });

  it('recusa relacionar o card com outro do mesmo quadro', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'relation',
      cardId: 'k-a',
      relatedCardId: 'k-b',
      on: true,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.conflict,
    });
  });
});

describe('sendCardChangeIntent: arquivar e restaurar', () => {
  const FAMILY = boardWithTodo([
    { id: 'k-a', title: 'Papel' },
    { id: 'k-b', title: 'Toner', parentId: 'k-a' },
    { id: 'k-c', title: 'Caneta' },
  ]);

  it('arquiva o card com os descendentes e relê as colunas para a contagem', async () => {
    const { service, store } = await loadedStore(FAMILY);
    const before = service.calls.length;

    const outcome = await store.send({ kind: 'archive-card', cardId: 'k-a' });

    const board = store.snapshot().board;
    expect(outcome.kind).toBe('done');
    expect(idsIn(board, 'todo')).toEqual(['k-c']);
    expect(laneOf(board, 'todo')?.cardCount).toBe(1);
    expect(methodsSince(service, before)).toEqual(['archiveCard', 'viewBoard']);
  });

  it('arquiva o filho e relê as colunas e o pai, que fica sem filhos', async () => {
    const { service, store } = await loadedStore(FAMILY);
    const before = service.calls.length;

    await store.send({ kind: 'archive-card', cardId: 'k-b' });

    const board = store.snapshot().board;
    expect(idsIn(board, 'todo')).toEqual(['k-a', 'k-c']);
    expect(cardOnScreen(board, 'k-a')?.children?.total).toBe(0);
    expect(methodsSince(service, before)).toEqual([
      'archiveCard',
      'viewBoard',
      'viewCard',
    ]);
  });

  it('restaura o card com os descendentes e relê o quadro inteiro', async () => {
    const { service, store } = await loadedStore(FAMILY);
    await store.send({ kind: 'archive-card', cardId: 'k-a' });
    const before = service.calls.length;

    await store.send({ kind: 'restore-card', cardId: 'k-a' });

    const board = store.snapshot().board;
    expect(idsIn(board, 'todo')).toEqual(['k-c', 'k-a', 'k-b']);
    expect(laneOf(board, 'todo')?.cardCount).toBe(3);
    expect(cardOnScreen(board, 'k-a')?.children?.total).toBe(1);
    expect(methodsSince(service, before)).toEqual([
      'restoreCard',
      'viewBoard',
      'listCards',
      'listCards',
      'listCards',
    ]);
  });

  it('recusa restaurar o card que não está arquivado', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({ kind: 'restore-card', cardId: 'k-a' });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.conflict,
    });
  });
});

describe('sendCardChangeIntent: copiar', () => {
  it('põe a cópia logo abaixo do original e não relê nada', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    const outcome = await store.send({ kind: 'copy-card', cardId: 'k-b' });

    const copyId = outcome.kind === 'done' ? outcome.createdId : undefined;
    const board = store.snapshot().board;
    expect(idsIn(board, 'todo')).toEqual(['k-a', 'k-b', copyId, 'k-c']);
    expect(titlesIn(board, 'todo')).toEqual([
      'Papel',
      'Toner',
      'Toner (cópia)',
      'Caneta',
    ]);
    expect(laneOf(board, 'todo')?.cardCount).toBe(4);
    expect(methodsSince(service, before)).toEqual(['copyCard']);
  });

  it('copia o filho e relê o pai, que ganha um filho', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Papel' },
        { id: 'k-b', title: 'Toner', parentId: 'k-a' },
      ]),
    );
    const before = service.calls.length;

    await store.send({ kind: 'copy-card', cardId: 'k-b' });

    expect(cardOnScreen(store.snapshot().board, 'k-a')?.children?.total).toBe(
      2,
    );
    expect(methodsSince(service, before)).toEqual(['copyCard', 'viewCard']);
  });

  it('copia o card com filhos e relê o quadro, porque só a cópia do escolhido volta', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Papel' },
        { id: 'k-b', title: 'Toner', parentId: 'k-a' },
        { id: 'k-c', title: 'Caneta' },
      ]),
    );
    const before = service.calls.length;

    const outcome = await store.send({ kind: 'copy-card', cardId: 'k-a' });

    const copyId = outcome.kind === 'done' ? outcome.createdId : undefined;
    const board = store.snapshot().board;
    const todo = laneOf(board, 'todo')?.cards ?? [];
    expect(todo.map((card) => card.title)).toEqual([
      'Papel',
      'Papel (cópia)',
      'Toner',
      'Toner',
      'Caneta',
    ]);
    expect(cardOnScreen(board, copyId as string)?.children?.total).toBe(1);
    expect(
      todo.filter((card) => card.parentId === copyId).map((card) => card.title),
    ).toEqual(['Toner']);
    expect(methodsSince(service, before)).toEqual([
      'copyCard',
      'viewBoard',
      'listCards',
      'listCards',
      'listCards',
    ]);
  });

  it('copia o card que a tela ainda não leu e põe a cópia no fim da coluna', async () => {
    const { service, store } = await loadedStore();
    service.pageSize = 2;
    await store.load();

    const outcome = await store.send({ kind: 'copy-card', cardId: 'k-c' });

    const copyId = outcome.kind === 'done' ? outcome.createdId : undefined;
    expect(idsIn(store.snapshot().board, 'todo')).toEqual([
      'k-a',
      'k-b',
      copyId,
    ]);
  });

  it('recusa copiar o card arquivado', async () => {
    const { store } = await loadedStore();
    await store.send({ kind: 'archive-card', cardId: 'k-a' });

    const outcome = await store.send({ kind: 'copy-card', cardId: 'k-a' });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.conflict,
    });
  });
});
