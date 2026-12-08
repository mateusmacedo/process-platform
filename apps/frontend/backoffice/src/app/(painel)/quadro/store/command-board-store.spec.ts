import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  LIMITED_BOARD_SEED,
  laneOf,
  methods,
  setupStore,
  titlesIn,
} from './command-store-test-kit';

describe('createCommandBoardStore: leitura', () => {
  it('lê o quadro e a primeira página de cada coluna', async () => {
    const { store } = setupStore(LIMITED_BOARD_SEED);

    const result = await store.load();

    expect(result.kind).toBe('found');
    const board = store.snapshot().board;
    expect(board?.lanes.map((lane) => lane.title)).toEqual([
      'A fazer',
      'Em andamento',
      'Concluído',
    ]);
    expect(titlesIn({ board, laneId: 'todo' })).toEqual([
      'Papel',
      'Toner',
      'Caneta',
    ]);
    expect(laneOf({ board, laneId: 'doing' })).toMatchObject({
      wipLimit: 1,
      wipStrict: true,
      cardCount: 1,
      page: { kind: 'ready', hasMore: false },
    });
    expect(board?.config.keyPrefix).toBe('CP');
    expect(store.snapshot().status).toEqual({ kind: 'saved' });
  });

  it('devolve a falha da leitura do quadro com o texto do code', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    service.failNext({
      method: 'viewBoard',
      failure: {
        kind: 'unexpected',
        status: 403,
        code: 'forbidden',
      },
    });

    const result = await store.load();

    expect(result).toEqual({
      kind: 'failed',
      message: BOARD_ERROR_MESSAGES.forbidden,
    });
  });

  it('lê os cards em páginas e busca a seguinte só quando pedem', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    service.setPageSize(2);
    await store.load();

    const first = laneOf({ board: store.snapshot().board, laneId: 'todo' });
    await store.loadMore('todo');
    const second = laneOf({ board: store.snapshot().board, laneId: 'todo' });
    await store.loadMore('todo');

    expect(first?.cards).toHaveLength(2);
    expect(first?.page).toEqual({ kind: 'ready', hasMore: true });
    expect(first?.cardCount).toBe(3);
    expect(second?.cards.map((card) => card.title)).toEqual([
      'Papel',
      'Toner',
      'Caneta',
    ]);
    expect(second?.page).toEqual({ kind: 'ready', hasMore: false });
    expect(
      methods(service).filter((name) => name === 'listCards'),
    ).toHaveLength(4);
  });

  it('mostra a falha da coluna na leitura dela e lê de novo quando pedem', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    service.failNext({ method: 'listCards', failure: { kind: 'network' } });
    await store.load();
    const failedLane = laneOf({
      board: store.snapshot().board,
      laneId: 'todo',
    });

    await store.loadMore('todo');

    expect(failedLane?.page).toEqual({
      kind: 'failed',
      message: expect.stringContaining('servidor'),
    });
    expect(
      titlesIn({ board: store.snapshot().board, laneId: 'todo' }),
    ).toHaveLength(3);
    expect(
      laneOf({ board: store.snapshot().board, laneId: 'todo' })?.page?.kind,
    ).toBe('ready');
  });

  it('ignora o pedido de mais cards da coluna que não existe', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    const before = service.calls.length;

    await store.loadMore('nenhuma');

    expect(service.calls).toHaveLength(before);
  });
});

describe('createCommandBoardStore: antes da leitura', () => {
  it('aceita a intenção e segue sem quadro na tela, porque ainda não há o que mostrar', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);

    const outcome = await store.send({ kind: 'add-column', name: 'Revisão' });

    expect(outcome.kind).toBe('done');
    expect(store.snapshot().board).toBeNull();
    expect(methods(service)).toEqual(['addColumn']);
  });
});
