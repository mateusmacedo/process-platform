import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  boardWithTodo,
  cardOnScreen,
  loadedStore,
  methodsSince,
} from './command-store-test-kit';

describe('sendCardExtraIntent: comentários', () => {
  it('escreve o comentário e devolve o id que o serviço deu', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    const outcome = await store.send({
      kind: 'add-comment',
      cardId: 'k-a',
      text: 'Conferir o preço',
    });

    const commentId = outcome.kind === 'done' ? outcome.createdId : undefined;
    expect(commentId).toBeDefined();
    expect(methodsSince({ service, after: before })).toEqual(['addComment']);
    const read = await store.readings.comments({ cardId: 'k-a' });
    expect(read.ok && read.value.items).toMatchObject([
      { id: commentId, text: 'Conferir o preço' },
    ]);
  });

  it('remove o comentário que a própria pessoa escreveu', async () => {
    const { store } = await loadedStore();
    const added = await store.send({
      kind: 'add-comment',
      cardId: 'k-a',
      text: 'Conferir',
    });
    const commentId = added.kind === 'done' ? added.createdId : undefined;

    const outcome = await store.send({
      kind: 'remove-comment',
      cardId: 'k-a',
      commentId: commentId as string,
      revision: 1,
    });

    const read = await store.readings.comments({ cardId: 'k-a' });
    expect(outcome).toEqual({ kind: 'done', createdId: undefined });
    expect(read.ok && read.value.items).toEqual([]);
  });

  it('recusa remover o comentário de outra pessoa com o texto do 403', async () => {
    const { store } = await loadedStore(
      boardWithTodo([
        {
          id: 'k-a',
          title: 'Papel',
          comments: [{ id: 'm-1', authorId: 'p-2', text: 'De outra pessoa' }],
        },
      ]),
    );

    const outcome = await store.send({
      kind: 'remove-comment',
      cardId: 'k-a',
      commentId: 'm-1',
      revision: 1,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.forbidden,
    });
  });

  it('recusa remover o comentário que não existe', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'remove-comment',
      cardId: 'k-a',
      commentId: 'm-9',
      revision: 1,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
  });
});

describe('sendCardExtraIntent: processo do card', () => {
  it('pede o início à mão e mostra a execução reservada no card', async () => {
    const { service, store } = await loadedStore();
    const startCardRun = vi.spyOn(service.cards, 'startCardRun');

    await store.send({
      kind: 'start-run',
      cardId: 'k-a',
      bindingKey: 'compras',
    });

    expect(startCardRun.mock.calls[0]?.[0]).toMatchObject({
      cardId: 'k-a',
      bindingKey: 'compras',
    });
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.run,
    ).toEqual({ runId: 'run-k-a', startPending: true });
  });

  it('delega a etapa e põe o card filho no fim da coluna do dono, com a tarefa', async () => {
    const { service, store } = await loadedStore();
    const delegateTask = vi.spyOn(service.cards, 'delegateTask');

    const outcome = await store.send({
      kind: 'delegate-task',
      cardId: 'k-a',
      taskId: 'run-1.a-1',
    });

    expect(delegateTask.mock.calls[0]?.[0]).toMatchObject({
      cardId: 'k-a',
      taskId: 'run-1.a-1',
    });
    expect(outcome.kind).toBe('done');
    const createdId = outcome.kind === 'done' ? outcome.createdId : undefined;
    const child = cardOnScreen({
      board: store.snapshot().board,
      cardId: createdId ?? '',
    });
    expect(child).toMatchObject({
      parentId: 'k-a',
      delegatedTaskId: 'run-1.a-1',
    });
  });
});
