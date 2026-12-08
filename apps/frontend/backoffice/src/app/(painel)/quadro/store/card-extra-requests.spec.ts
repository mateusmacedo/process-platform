import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import { runningCard, runOf } from '../model/process-test-data';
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
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
  });
});

describe('sendCardExtraIntent: campos de transição', () => {
  it('grava a execução do processo no card e a tira com null', async () => {
    const { service, store } = await loadedStore();
    const run = runOf(runningCard({ id: 'k-a' }));
    const storeCardLegacy = vi.spyOn(service.cards, 'storeCardLegacy');

    await store.send({ kind: 'card-process', cardId: 'k-a', process: run });
    const running = cardOnScreen({
      board: store.snapshot().board,
      cardId: 'k-a',
    })?.process;
    await store.send({ kind: 'card-process', cardId: 'k-a', process: null });

    expect(storeCardLegacy.mock.calls[0][0]).toMatchObject({
      field: 'process',
      value: run,
    });
    expect(running).toEqual(run);
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.process,
    ).toBeUndefined();
  });

  it('grava a etapa de outro card que este executa e desfaz a ligação com null', async () => {
    const { service, store } = await loadedStore();
    const storeCardLegacy = vi.spyOn(service.cards, 'storeCardLegacy');
    const link = { cardId: 'k-b', tokenId: 'token-1' };

    await store.send({ kind: 'card-step-of', cardId: 'k-a', stepOf: link });
    const linked = cardOnScreen({
      board: store.snapshot().board,
      cardId: 'k-a',
    })?.stepOf;
    await store.send({ kind: 'card-step-of', cardId: 'k-a', stepOf: null });

    expect(storeCardLegacy.mock.calls[0][0]).toMatchObject({
      field: 'stepOf',
      value: link,
    });
    expect(linked).toEqual(link);
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.stepOf,
    ).toBeUndefined();
  });
});
