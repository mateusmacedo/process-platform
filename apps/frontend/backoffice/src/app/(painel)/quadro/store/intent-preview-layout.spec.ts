import type { Board } from '../model/board';
import { boardProcess, runningCard, runOf } from '../model/process-test-data';
import type { BoardIntent } from './board-intents';
import { previewIntent } from './intent-preview';
import { PREVIEW_BOARD } from './intent-preview-test-data';

const PREVIEW_WITH_LABELS: Board = {
  ...PREVIEW_BOARD,
  labels: [
    { id: 'l-1', name: 'Urgente', color: 'danger' },
    { id: 'l-2', name: 'Fornecedor', color: 'info' },
  ],
};

describe('previewIntent: catálogos', () => {
  it('muda o nome e a cor da etiqueta, e só a dela', () => {
    const board = previewIntent({
      board: PREVIEW_WITH_LABELS,
      intent: {
        kind: 'edit-label',
        labelId: 'l-1',
        name: 'Crítico',
        color: 'warning',
      },
    });

    expect(board.labels).toEqual([
      { id: 'l-1', name: 'Crítico', color: 'warning' },
      { id: 'l-2', name: 'Fornecedor', color: 'info' },
    ]);
  });

  it('mantém o nome e a cor da etiqueta que a intenção não muda', () => {
    const board = previewIntent({
      board: PREVIEW_WITH_LABELS,
      intent: {
        kind: 'edit-label',
        labelId: 'l-1',
        color: 'success',
      },
    });

    expect(board.labels[0]).toEqual({
      id: 'l-1',
      name: 'Urgente',
      color: 'success',
    });
  });

  it('muda o nome e a cor do tipo, e só os dele', () => {
    const board = previewIntent({
      board: PREVIEW_BOARD,
      intent: {
        kind: 'edit-card-type',
        typeId: 't-task',
        name: 'Atividade',
        color: 'danger',
      },
    });

    expect(board.config.cardTypes).toEqual([
      { id: 't-order', name: 'Pedido', color: 'info' },
      { id: 't-task', name: 'Atividade', color: 'danger' },
    ]);
  });

  it('mantém o nome e a cor do tipo que a intenção não muda e aceita quadro sem tipos', () => {
    const kept = previewIntent({
      board: PREVIEW_BOARD,
      intent: {
        kind: 'edit-card-type',
        typeId: 't-task',
      },
    });
    const withoutTypes = previewIntent({
      board: { ...PREVIEW_BOARD, config: { keyPrefix: 'CP' } },
      intent: { kind: 'edit-card-type', typeId: 't-task', name: 'X' },
    });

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
    const hidden = previewIntent({
      board: PREVIEW_BOARD,
      intent: {
        kind: 'show-column',
        columnId: 'done',
        hidden: true,
      },
    });
    const locked = previewIntent({
      board: hidden,
      intent: {
        kind: 'lock-column',
        columnId: 'done',
        locked: true,
      },
    });

    expect(locked.lanes[1]).toMatchObject({ hidden: true, locked: true });
    expect(locked.lanes[0]).toBe(PREVIEW_BOARD.lanes[0]);
  });

  it('põe o limite rígido na coluna', () => {
    const board = previewIntent({
      board: PREVIEW_BOARD,
      intent: {
        kind: 'wip-limit',
        columnId: 'todo',
        limit: 4,
        strict: true,
      },
    });

    expect(board.lanes[0]).toMatchObject({ wipLimit: 4, wipStrict: true });
  });

  it('muda o prefixo do código e liga a regra e a coluna de conclusão', () => {
    let board = previewIntent({
      board: PREVIEW_BOARD,
      intent: {
        kind: 'code-prefix',
        codePrefix: 'CMP',
      },
    });
    board = previewIntent({
      board,
      intent: {
        kind: 'rule',
        rule: 'doneWaitsBlockers',
        enabled: true,
      },
    });
    board = previewIntent({
      board,
      intent: { kind: 'done-column', columnId: 'done' },
    });

    expect(board.config).toMatchObject({
      keyPrefix: 'CMP',
      rules: { doneWaitsBlockers: true },
      doneLaneId: 'done',
    });
  });

  it('muda a ordem das colunas', () => {
    const board = previewIntent({
      board: PREVIEW_BOARD,
      intent: {
        kind: 'move-column',
        columnId: 'done',
        index: 0,
      },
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
    expect(previewIntent({ board: PREVIEW_BOARD, intent })).toBe(PREVIEW_BOARD);
  });
});
