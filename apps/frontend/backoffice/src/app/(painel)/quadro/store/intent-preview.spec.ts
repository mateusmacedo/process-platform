import type { Board, BoardCard } from '../model/board';
import { boardProcess, runningCard, runOf } from '../model/process-test-data';
import type { BoardIntent } from './board-intents';
import { previewIntent } from './intent-preview';

const CARD: BoardCard = {
  id: 'k-1',
  title: 'Papel',
  typeId: 't-order',
  labelIds: ['l-1'],
  dueDate: '2026-12-10',
  dueDone: true,
  assigneeId: 'p-1',
  checklist: [
    { id: 'i-1', text: 'Cotar', done: false },
    { id: 'i-2', text: 'Comprar', done: false },
  ],
  fields: { valor: 1, nota: 'x' },
};

const BOARD: Board = {
  lanes: [
    {
      id: 'todo',
      title: 'A fazer',
      cards: [CARD, { id: 'k-2', title: 'Toner' }],
    },
    { id: 'done', title: 'Concluído', cards: [] },
  ],
  archive: [],
  labels: [],
  nextNumber: 3,
  config: {
    keyPrefix: 'CP',
    cardTypes: [
      { id: 't-order', name: 'Pedido', color: 'info' },
      { id: 't-task', name: 'Tarefa', color: 'primary' },
    ],
  },
};

const WITH_LABELS: Board = {
  ...BOARD,
  labels: [
    { id: 'l-1', name: 'Urgente', color: 'danger' },
    { id: 'l-2', name: 'Fornecedor', color: 'info' },
  ],
};

function cardAfter(intent: BoardIntent, board: Board = BOARD): BoardCard {
  return previewIntent(board, intent).lanes[0].cards[0];
}

describe('previewIntent: conteúdo do card', () => {
  it('põe a etiqueta sem repeti-la e a tira', () => {
    const added = cardAfter({
      kind: 'card-label',
      cardId: 'k-1',
      labelId: 'l-2',
      on: true,
    });
    const repeated = cardAfter({
      kind: 'card-label',
      cardId: 'k-1',
      labelId: 'l-1',
      on: true,
    });
    const removed = cardAfter({
      kind: 'card-label',
      cardId: 'k-1',
      labelId: 'l-1',
      on: false,
    });

    expect(added.labelIds).toEqual(['l-1', 'l-2']);
    expect(repeated.labelIds).toEqual(['l-1']);
    expect(removed.labelIds).toEqual([]);
  });

  it('muda o prazo e mantém o cumprido', () => {
    const card = cardAfter({ kind: 'due', cardId: 'k-1', date: '2026-12-20' });

    expect(card).toMatchObject({ dueDate: '2026-12-20', dueDone: true });
  });

  it('tira o prazo e o cumprido junto', () => {
    const card = cardAfter({ kind: 'due', cardId: 'k-1', date: null });

    expect(card).toMatchObject({ dueDate: undefined, dueDone: false });
  });

  it('marca e desmarca o prazo como cumprido', () => {
    const reopened = cardAfter({
      kind: 'due-done',
      cardId: 'k-1',
      done: false,
    });
    const done = previewIntent(BOARD, {
      kind: 'due-done',
      cardId: 'k-1',
      done: true,
    }).lanes[0].cards[0];

    expect(reopened.dueDone).toBe(false);
    expect(done.dueDone).toBe(true);
  });

  it('escolhe e tira o responsável', () => {
    const chosen = cardAfter({
      kind: 'assignee',
      cardId: 'k-1',
      personId: 'p-2',
    });
    const removed = cardAfter({
      kind: 'assignee',
      cardId: 'k-1',
      personId: null,
    });

    expect(chosen.assigneeId).toBe('p-2');
    expect(removed.assigneeId).toBeUndefined();
  });

  it('marca só o item pedido do checklist', () => {
    const card = cardAfter({
      kind: 'check-item',
      cardId: 'k-1',
      itemId: 'i-2',
      done: true,
    });

    expect(card.checklist).toEqual([
      { id: 'i-1', text: 'Cotar', done: false },
      { id: 'i-2', text: 'Comprar', done: true },
    ]);
  });

  it('marca o item de um card sem checklist sem inventar itens', () => {
    const board = previewIntent(BOARD, {
      kind: 'check-item',
      cardId: 'k-2',
      itemId: 'i-1',
      done: true,
    });

    expect(board.lanes[0].cards[1].checklist).toEqual([]);
  });

  it('escolhe o tipo com os valores dos campos, sem os que vêm nulos', () => {
    const card = cardAfter({
      kind: 'set-card-type',
      cardId: 'k-1',
      typeId: 't-task',
      fields: { valor: 2, nota: null },
    });

    expect(card).toMatchObject({ typeId: 't-task', fields: { valor: 2 } });
  });

  it('escolhe o tipo sem valores quando a intenção não os leva', () => {
    const card = cardAfter({
      kind: 'set-card-type',
      cardId: 'k-1',
      typeId: 't-task',
    });

    expect(card.fields).toEqual({});
  });

  it('volta o card ao tipo padrão, sem valores', () => {
    const card = cardAfter({
      kind: 'set-card-type',
      cardId: 'k-1',
      typeId: null,
    });

    expect(card).toMatchObject({ typeId: undefined, fields: {} });
  });

  it('muda os valores dos campos e tira o campo que vem nulo', () => {
    const card = cardAfter({
      kind: 'edit-card',
      cardId: 'k-1',
      fields: { valor: 5, nota: null, novo: true },
    });

    expect(card.fields).toEqual({ valor: 5, novo: true });
  });

  it('muda um campo e mantém os outros valores do card', () => {
    const card = cardAfter({
      kind: 'edit-card',
      cardId: 'k-1',
      fields: { valor: 9 },
    });

    expect(card.fields).toEqual({ valor: 9, nota: 'x' });
  });

  it('põe a primeira etiqueta no card que não tinha nenhuma', () => {
    const board = previewIntent(BOARD, {
      kind: 'card-label',
      cardId: 'k-2',
      labelId: 'l-1',
      on: true,
    });

    expect(board.lanes[0].cards[1].labelIds).toEqual(['l-1']);
  });

  it('edita um card sem campos e mantém os campos quando a intenção não os leva', () => {
    const untouched = cardAfter({
      kind: 'edit-card',
      cardId: 'k-1',
      title: 'A4',
    });
    const fromScratch = previewIntent(BOARD, {
      kind: 'edit-card',
      cardId: 'k-2',
      fields: { valor: 1 },
    }).lanes[0].cards[1];

    expect(untouched.fields).toEqual({ valor: 1, nota: 'x' });
    expect(fromScratch.fields).toEqual({ valor: 1 });
  });

  it('não mexe no que não está na tela', () => {
    expect(
      previewIntent(BOARD, { kind: 'due', cardId: 'k-9', date: null }),
    ).toBe(BOARD);
    expect(
      previewIntent(BOARD, {
        kind: 'assignee',
        cardId: 'k-9',
        personId: 'p-1',
      }),
    ).toBe(BOARD);
  });
});

describe('previewIntent: catálogos', () => {
  it('muda o nome e a cor da etiqueta, e só a dela', () => {
    const board = previewIntent(WITH_LABELS, {
      kind: 'edit-label',
      labelId: 'l-1',
      name: 'Crítico',
      color: 'warning',
    });

    expect(board.labels).toEqual([
      { id: 'l-1', name: 'Crítico', color: 'warning' },
      { id: 'l-2', name: 'Fornecedor', color: 'info' },
    ]);
  });

  it('mantém o nome e a cor da etiqueta que a intenção não muda', () => {
    const board = previewIntent(WITH_LABELS, {
      kind: 'edit-label',
      labelId: 'l-1',
      color: 'success',
    });

    expect(board.labels[0]).toEqual({
      id: 'l-1',
      name: 'Urgente',
      color: 'success',
    });
  });

  it('muda o nome e a cor do tipo, e só os dele', () => {
    const board = previewIntent(BOARD, {
      kind: 'edit-card-type',
      typeId: 't-task',
      name: 'Atividade',
      color: 'danger',
    });

    expect(board.config.cardTypes).toEqual([
      { id: 't-order', name: 'Pedido', color: 'info' },
      { id: 't-task', name: 'Atividade', color: 'danger' },
    ]);
  });

  it('mantém o nome e a cor do tipo que a intenção não muda e aceita quadro sem tipos', () => {
    const kept = previewIntent(BOARD, {
      kind: 'edit-card-type',
      typeId: 't-task',
    });
    const withoutTypes = previewIntent(
      { ...BOARD, config: { keyPrefix: 'CP' } },
      { kind: 'edit-card-type', typeId: 't-task', name: 'X' },
    );

    expect(kept.config.cardTypes?.[1]).toEqual({
      id: 't-task',
      name: 'Tarefa',
      color: 'primary',
    });
    expect(withoutTypes.config.cardTypes).toBeUndefined();
  });
});

describe('previewIntent: colunas e quadro', () => {
  it('esconde e trava a coluna', () => {
    const hidden = previewIntent(BOARD, {
      kind: 'show-column',
      columnId: 'done',
      hidden: true,
    });
    const locked = previewIntent(hidden, {
      kind: 'lock-column',
      columnId: 'done',
      locked: true,
    });

    expect(locked.lanes[1]).toMatchObject({ hidden: true, locked: true });
    expect(locked.lanes[0]).toBe(BOARD.lanes[0]);
  });

  it('põe o limite rígido na coluna', () => {
    const board = previewIntent(BOARD, {
      kind: 'wip-limit',
      columnId: 'todo',
      limit: 4,
      strict: true,
    });

    expect(board.lanes[0]).toMatchObject({ wipLimit: 4, wipStrict: true });
  });

  it('muda o prefixo do código e liga a regra e a coluna de conclusão', () => {
    let board = previewIntent(BOARD, {
      kind: 'code-prefix',
      codePrefix: 'CMP',
    });
    board = previewIntent(board, {
      kind: 'rule',
      rule: 'doneWaitsBlockers',
      enabled: true,
    });
    board = previewIntent(board, { kind: 'done-column', columnId: 'done' });

    expect(board.config).toMatchObject({
      keyPrefix: 'CMP',
      rules: { doneWaitsBlockers: true },
      doneLaneId: 'done',
    });
  });

  it('muda a ordem das colunas', () => {
    const board = previewIntent(BOARD, {
      kind: 'move-column',
      columnId: 'done',
      index: 0,
    });

    expect(board.lanes.map((lane) => lane.id)).toEqual(['done', 'todo']);
  });
});

describe('previewIntent: o que espera a resposta do serviço', () => {
  const process = boardProcess();
  const WAITING: readonly BoardIntent[] = [
    { kind: 'add-card', columnId: 'todo', title: 'Novo' },
    { kind: 'add-checklist-item', cardId: 'k-1', text: 'Novo' },
    { kind: 'remove-checklist-item', cardId: 'k-1', itemId: 'i-1' },
    { kind: 'convert-checklist-item', cardId: 'k-1', itemId: 'i-1' },
    { kind: 'parent', cardId: 'k-1', parentId: 'k-2' },
    { kind: 'blocker', cardId: 'k-1', blockerId: 'k-2', on: true },
    { kind: 'archive-card', cardId: 'k-1' },
    { kind: 'restore-card', cardId: 'k-1' },
    { kind: 'copy-card', cardId: 'k-1' },
    { kind: 'relation', cardId: 'k-1', relatedCardId: 'k-9', on: true },
    { kind: 'add-comment', cardId: 'k-1', text: 'Oi' },
    { kind: 'remove-comment', cardId: 'k-1', commentId: 'm-1' },
    { kind: 'add-attachment', cardId: 'k-1', name: 'a', url: 'https://a.com' },
    { kind: 'remove-attachment', cardId: 'k-1', attachmentId: 'a-1' },
    {
      kind: 'card-process',
      cardId: 'k-1',
      process: runOf(runningCard({ id: 'k-1' })),
    },
    { kind: 'card-step-of', cardId: 'k-1', stepOf: null },
    { kind: 'add-label', name: 'Nova', color: 'info' },
    { kind: 'remove-label', labelId: 'l-1' },
    { kind: 'add-card-type', name: 'Novo', color: 'info' },
    { kind: 'card-type-fields', typeId: 't-task', fields: [] },
    { kind: 'remove-card-type', typeId: 't-task' },
    { kind: 'legacy-bindings', startBindings: [], processes: [process] },
    { kind: 'add-column', name: 'Nova' },
    { kind: 'remove-column', columnId: 'done' },
  ];

  it.each(WAITING)('não muda o quadro para %j', (intent) => {
    expect(previewIntent(BOARD, intent)).toBe(BOARD);
  });
});
