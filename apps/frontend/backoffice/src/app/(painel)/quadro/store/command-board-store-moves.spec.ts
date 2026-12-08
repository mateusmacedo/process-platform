import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  LIMITED_BOARD_SEED,
  laneOf,
  setupStore,
  titlesIn,
} from './command-store-test-kit';

describe('createCommandBoardStore: movimento', () => {
  it('mostra o movimento na hora e confirma com o card que o serviço devolve', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();

    const sent = store.send({
      kind: 'move-card',
      cardId: 'k-a',
      columnId: 'done',
    });
    const preview = store.snapshot();
    const outcome = await sent;

    expect(titlesIn({ board: preview.board, laneId: 'done' })).toEqual([
      'Papel',
    ]);
    expect(preview.status).toEqual({ kind: 'pending' });
    expect(outcome).toEqual({ kind: 'done', createdId: undefined });
    const board = store.snapshot().board;
    expect(titlesIn({ board, laneId: 'todo' })).toEqual(['Toner', 'Caneta']);
    expect(laneOf({ board, laneId: 'todo' })?.cardCount).toBe(2);
    expect(laneOf({ board, laneId: 'done' })?.cardCount).toBe(1);
    expect(service.calls.at(-1)).toEqual({
      method: 'moveCard',
      idempotencyKey: 'key-1',
      revision: undefined,
    });
  });

  it('reordena na mesma coluna, antes do card pedido', async () => {
    const { store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();

    await store.send({
      kind: 'move-card',
      cardId: 'k-c',
      columnId: 'todo',
      beforeCardId: 'k-a',
    });

    expect(titlesIn({ board: store.snapshot().board, laneId: 'todo' })).toEqual(
      ['Caneta', 'Papel', 'Toner'],
    );
    expect(
      laneOf({ board: store.snapshot().board, laneId: 'todo' })?.cardCount,
    ).toBe(3);
  });

  it('no limite rígido, diz a ocupação e onde o card continua, e o devolve à origem', async () => {
    const { store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();

    const outcome = await store.send({
      kind: 'move-card',
      cardId: 'k-a',
      columnId: 'doing',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message:
        'Em andamento está com 1 de 1 cartão. Seu cartão continua em A fazer.',
    });
    expect(
      titlesIn({ board: store.snapshot().board, laneId: 'todo' }),
    ).toContain('Papel');
    expect(
      titlesIn({ board: store.snapshot().board, laneId: 'doing' }),
    ).toEqual(['Cadeira']);
  });

  it('sem conseguir reler as colunas, usa o texto do code no limite', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    service.failNext({
      method: 'moveCard',
      failure: {
        kind: 'unexpected',
        status: 409,
        code: 'column_wip_limit',
      },
    });
    service.failNext({ method: 'viewBoard', failure: { kind: 'network' } });

    const outcome = await store.send({
      kind: 'move-card',
      cardId: 'k-a',
      columnId: 'done',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.column_wip_limit,
    });
  });

  it('recusa com o texto do code o movimento para a coluna travada', async () => {
    const { store } = setupStore({
      id: 'b-2',
      name: 'Travado',
      columns: [
        { id: 'a', name: 'A', cards: [{ id: 'k-1', title: 'Um' }] },
        { id: 'b', name: 'B', locked: true },
      ],
    });
    await store.load();

    const outcome = await store.send({
      kind: 'move-card',
      cardId: 'k-1',
      columnId: 'b',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.column_locked,
    });
  });

  it('para na falha passageira e repete a mesma chave na nova tentativa', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    service.failNext({ method: 'moveCard', failure: { kind: 'network' } });

    const sent = store.send({
      kind: 'move-card',
      cardId: 'k-a',
      columnId: 'done',
    });
    await store.flush();
    const stalled = store.snapshot();
    store.retry();
    const outcome = await sent;

    expect(stalled.status).toMatchObject({ kind: 'failed', busy: false });
    expect(titlesIn({ board: stalled.board, laneId: 'done' })).toEqual([
      'Papel',
    ]);
    expect(outcome.kind).toBe('done');
    const moves = service.calls.filter((call) => call.method === 'moveCard');
    expect(moves.map((call) => call.idempotencyKey)).toEqual([
      'key-1',
      'key-1',
    ]);
    expect(store.snapshot().status).toEqual({ kind: 'saved' });
  });

  it('envia as intenções uma de cada vez, na ordem pedida', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();

    const first = store.send({
      kind: 'move-card',
      cardId: 'k-a',
      columnId: 'done',
    });
    const second = store.send({
      kind: 'move-card',
      cardId: 'k-b',
      columnId: 'done',
    });
    await Promise.all([first, second]);

    expect(titlesIn({ board: store.snapshot().board, laneId: 'done' })).toEqual(
      ['Papel', 'Toner'],
    );
    expect(
      service.calls
        .filter((call) => call.method === 'moveCard')
        .map((call) => call.idempotencyKey),
    ).toEqual(['key-1', 'key-2']);
  });
});
