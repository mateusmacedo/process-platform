import { boardProcess } from '../model/process-test-data';
import type { BoardIntent } from './board-intents';
import { createFakeBoardService } from './board-service-test-kit';
import {
  BOARD_SEED,
  boardWithTodo,
  cardOnScreen,
  idsIn,
  loadedStore,
  methodsSince,
  WORKSPACE_ID,
} from './command-store-test-kit';
import { sendIntent } from './intent-requests';
import { createRevisionBook } from './revision-book';

const ROUTE_BY_INTENT: ReadonlyArray<readonly [BoardIntent, string]> = [
  [{ kind: 'add-card', columnId: 'todo', title: 'Novo' }, 'createCard'],
  [{ kind: 'edit-card', cardId: 'k-a', title: 'Novo' }, 'editCard'],
  [{ kind: 'move-card', cardId: 'k-a', columnId: 'done' }, 'moveCard'],
  [{ kind: 'add-column', name: 'Nova' }, 'addColumn'],
  [{ kind: 'rename-column', columnId: 'todo', name: 'Fila' }, 'renameColumn'],
  [{ kind: 'remove-column', columnId: 'done' }, 'removeColumn'],
  [{ kind: 'move-column', columnId: 'done', index: 0 }, 'moveColumn'],
  [{ kind: 'show-column', columnId: 'done', hidden: true }, 'showColumn'],
  [{ kind: 'lock-column', columnId: 'done', locked: true }, 'lockColumn'],
  [
    { kind: 'wip-limit', columnId: 'done', limit: 3, strict: true },
    'chooseWipLimit',
  ],
  [{ kind: 'done-column', columnId: 'done' }, 'chooseDoneColumn'],
  [{ kind: 'rule', rule: 'childInherits', enabled: true }, 'chooseRule'],
  [{ kind: 'code-prefix', codePrefix: 'CMP' }, 'changeBoard'],
  [{ kind: 'add-card-type', name: 'Novo', color: 'info' }, 'addCardType'],
  [
    { kind: 'edit-card-type', typeId: 't-task', name: 'Outro' },
    'changeCardType',
  ],
  [
    { kind: 'card-type-fields', typeId: 't-task', fields: [] },
    'defineCardTypeFields',
  ],
  [{ kind: 'remove-card-type', typeId: 't-task' }, 'removeCardType'],
  [{ kind: 'add-label', name: 'Nova', color: 'info' }, 'addLabel'],
  [{ kind: 'edit-label', labelId: 'l-1', name: 'Outra' }, 'changeLabel'],
  [{ kind: 'remove-label', labelId: 'l-1' }, 'removeLabel'],
  [
    {
      kind: 'legacy-bindings',
      startBindings: [],
      processes: [boardProcess()],
    },
    'storeLegacyBindings',
  ],
  [{ kind: 'add-comment', cardId: 'k-a', text: 'Oi' }, 'addComment'],
  [
    { kind: 'remove-comment', cardId: 'k-a', commentId: 'm-1' },
    'removeComment',
  ],
  [
    {
      kind: 'add-attachment',
      cardId: 'k-a',
      name: 'Site',
      url: 'https://exemplo.com',
    },
    'attachLink',
  ],
  [
    {
      kind: 'add-attachment',
      cardId: 'k-a',
      name: 'plano.txt',
      url: 'data:text/plain;base64,YWJj',
    },
    'attachFile',
  ],
  [
    { kind: 'remove-attachment', cardId: 'k-a', attachmentId: 'a-1' },
    'removeAttachment',
  ],
  [{ kind: 'card-process', cardId: 'k-a', process: null }, 'storeCardLegacy'],
  [{ kind: 'card-step-of', cardId: 'k-a', stepOf: null }, 'storeCardLegacy'],
  [{ kind: 'set-card-type', cardId: 'k-a', typeId: null }, 'chooseCardType'],
  [
    { kind: 'card-label', cardId: 'k-a', labelId: 'l-1', on: true },
    'chooseCardLabel',
  ],
  [{ kind: 'due', cardId: 'k-a', date: null }, 'chooseDue'],
  [{ kind: 'due-done', cardId: 'k-a', done: true }, 'completeDue'],
  [{ kind: 'assignee', cardId: 'k-a', personId: null }, 'chooseAssignee'],
  [
    { kind: 'add-checklist-item', cardId: 'k-a', text: 'Cotar' },
    'addChecklistItem',
  ],
  [
    { kind: 'check-item', cardId: 'k-a', itemId: 'i-1', done: true },
    'checkChecklistItem',
  ],
  [
    { kind: 'remove-checklist-item', cardId: 'k-a', itemId: 'i-1' },
    'removeChecklistItem',
  ],
  [
    { kind: 'convert-checklist-item', cardId: 'k-a', itemId: 'i-1' },
    'convertChecklistItem',
  ],
  [{ kind: 'parent', cardId: 'k-a', parentId: null }, 'chooseParent'],
  [
    { kind: 'blocker', cardId: 'k-a', blockerId: 'k-b', on: true },
    'chooseBlocker',
  ],
  [{ kind: 'archive-card', cardId: 'k-a' }, 'archiveCard'],
  [{ kind: 'restore-card', cardId: 'k-a' }, 'restoreCard'],
  [{ kind: 'copy-card', cardId: 'k-a' }, 'copyCard'],
  [
    { kind: 'relation', cardId: 'k-a', relatedCardId: 'k-x', on: true },
    'chooseRelation',
  ],
];

describe('sendIntent: despacho', () => {
  it.each(ROUTE_BY_INTENT)(
    'a intenção %j vira a chamada %s',
    async (intent, method) => {
      const service = createFakeBoardService();
      service.seed(BOARD_SEED);
      const scope = {
        api: service,
        workspaceId: WORKSPACE_ID,
        boardId: 'b-1',
        revisions: createRevisionBook(),
      };

      await sendIntent({ scope, intent, idempotencyKey: 'key-1' });

      expect(service.calls.map((call) => call.method)).toEqual([method]);
      expect(service.calls[0].idempotencyKey).toBe('key-1');
    },
  );
});

describe('sendIntent: card', () => {
  it('cria o card filho e relê o pai com a contagem de filhos', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    const outcome = await store.send({
      kind: 'add-card',
      columnId: 'doing',
      title: 'Filho',
      parentId: 'k-a',
    });

    const childId = outcome.kind === 'done' ? outcome.createdId : undefined;
    const board = store.snapshot().board;
    expect(idsIn(board, 'doing')).toEqual(['k-d', childId]);
    expect(cardOnScreen(board, childId as string)?.parentId).toBe('k-a');
    expect(cardOnScreen(board, 'k-a')?.children).toEqual({ total: 1, done: 0 });
    expect(methodsSince(service, before)).toEqual(['createCard', 'viewCard']);
  });

  it('cria o card sem pai sem reler nenhum outro', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    await store.send({ kind: 'add-card', columnId: 'done', title: 'Mesa' });

    expect(methodsSince(service, before)).toEqual(['createCard']);
  });

  it('recusa criar o card filho de um pai que não está no quadro', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'add-card',
      columnId: 'done',
      title: 'Órfão',
      parentId: 'k-9',
    });

    expect(outcome.kind).toBe('refused');
    expect(idsIn(store.snapshot().board, 'done')).toEqual([]);
  });

  it('move o filho e relê o pai', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Pai' },
        { id: 'k-b', title: 'Filho', parentId: 'k-a' },
      ]),
    );
    const before = service.calls.length;

    await store.send({ kind: 'move-card', cardId: 'k-b', columnId: 'done' });

    expect(idsIn(store.snapshot().board, 'done')).toEqual(['k-b']);
    expect(methodsSince(service, before)).toEqual(['moveCard', 'viewCard']);
  });

  it('move o card sem pai sem reler nenhum outro', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    await store.send({ kind: 'move-card', cardId: 'k-a', columnId: 'done' });

    expect(methodsSince(service, before)).toEqual(['moveCard']);
  });

  it('edita o card com a revisão lida e a seguinte leva a revisão nova', async () => {
    const { service, store } = await loadedStore();

    await store.send({ kind: 'edit-card', cardId: 'k-a', title: 'Papel A4' });
    const first = service.calls.at(-1)?.revision;
    await store.send({ kind: 'edit-card', cardId: 'k-a', title: 'Papel A3' });

    expect(first).toBe(1);
    expect(service.calls.at(-1)?.revision).toBe(2);
  });

  it('edita os campos do tipo e tira o valor de um campo com null', async () => {
    const { store } = await loadedStore(
      boardWithTodo([
        {
          id: 'k-a',
          title: 'Papel',
          typeId: 't-order',
          fields: { valor: 10, nota: 'urgente' },
        },
      ]),
    );

    await store.send({
      kind: 'edit-card',
      cardId: 'k-a',
      fields: { valor: 12, nota: null },
    });

    expect(cardOnScreen(store.snapshot().board, 'k-a')?.fields).toEqual({
      valor: 12,
    });
  });

  it('edita um campo e mantém os outros valores do card', async () => {
    const { store } = await loadedStore(
      boardWithTodo([
        {
          id: 'k-a',
          title: 'Papel',
          typeId: 't-order',
          fields: { valor: 10, nota: 'urgente' },
        },
      ]),
    );

    await store.send({
      kind: 'edit-card',
      cardId: 'k-a',
      fields: { nota: 'normal' },
    });

    expect(cardOnScreen(store.snapshot().board, 'k-a')?.fields).toEqual({
      valor: 10,
      nota: 'normal',
    });
  });

  it('recusa a edição que deixa um campo obrigatório sem valor, com os campos no desfecho', async () => {
    const { store } = await loadedStore(
      boardWithTodo([
        {
          id: 'k-a',
          title: 'Papel',
          typeId: 't-order',
          fields: { valor: 10 },
        },
      ]),
    );

    const outcome = await store.send({
      kind: 'edit-card',
      cardId: 'k-a',
      fields: { valor: null },
    });

    expect(outcome).toMatchObject({
      kind: 'refused',
      fields: [{ name: 'valor', message: 'campo obrigatório' }],
    });
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.fields).toEqual({
      valor: 10,
    });
  });
});
