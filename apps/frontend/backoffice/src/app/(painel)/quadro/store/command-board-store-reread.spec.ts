import { createFakeBoardService } from './board-service-test-kit';
import { createCommandBoardStore } from './command-board-store';
import {
  LIMITED_BOARD_SEED,
  setupStore,
  titlesIn,
} from './command-store-test-kit';

describe('createCommandBoardStore: releitura e espera', () => {
  it('relê o quadro quando nada espera para ser enviado', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    service.editElsewhere({ cardId: 'k-a', title: 'Papel novo' });

    const fresh = await store.refresh();

    expect(titlesIn({ board: fresh, laneId: 'todo' })[0]).toBe('Papel novo');
  });

  it('relê o quadro sem esvaziar as colunas no meio da leitura', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    service.editElsewhere({ cardId: 'k-a', title: 'Papel novo' });
    const cardsSeen: number[] = [];
    const stop = store.subscribe(() => {
      const board = store.snapshot().board;
      cardsSeen.push(titlesIn({ board, laneId: 'todo' }).length);
    });

    await store.refresh();
    stop();

    expect(cardsSeen.length).toBeGreaterThan(0);
    expect(Math.min(...cardsSeen)).toBeGreaterThan(0);
  });

  it('não relê com intenção esperando, nem quando a leitura falha', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    service.failNext({ method: 'moveCard', failure: { kind: 'timeout' } });
    void store.send({ kind: 'move-card', cardId: 'k-a', columnId: 'done' });
    await store.flush();

    const whilePending = await store.refresh();

    expect(whilePending).toBeNull();
    const idle = setupStore(LIMITED_BOARD_SEED);
    await idle.store.load();
    idle.service.failNext({
      method: 'viewBoard',
      failure: { kind: 'network' },
    });
    expect(await idle.store.refresh()).toBeNull();
  });

  it('relê só o card pedido, com o que o serviço mudou nele', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    service.editElsewhere({ cardId: 'k-a', title: 'Papel novo' });

    await store.rereadCard('k-a');

    expect(titlesIn({ board: store.snapshot().board, laneId: 'todo' })[0]).toBe(
      'Papel novo',
    );
  });

  it('avisa quem acompanha a cada mudança, até deixar de acompanhar', async () => {
    const { store } = setupStore(LIMITED_BOARD_SEED);
    const listener = vi.fn();
    const stop = store.subscribe(listener);
    await store.load();
    const calls = listener.mock.calls.length;
    stop();

    await store.send({ kind: 'add-column', name: 'Nova' });

    expect(calls).toBeGreaterThan(0);
    expect(listener).toHaveBeenCalledTimes(calls);
  });

  it('não faz nada na nova tentativa sem falha', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    const before = service.calls.length;

    store.retry();

    expect(service.calls).toHaveLength(before);
  });

  it('sem gerador de chave, cada intenção leva uma chave aleatória', async () => {
    const service = createFakeBoardService();
    service.seed(LIMITED_BOARD_SEED);
    const store = createCommandBoardStore({
      api: service,
      workspaceId: 'w-1',
      boardId: 'b-1',
    });
    await store.load();

    await store.send({ kind: 'add-column', name: 'Nova' });

    expect(service.calls.at(-1)?.idempotencyKey).toMatch(/^[0-9a-f-]{36}$/);
  });

  it('no 412 da edição, mantém o card da tela quando a releitura falha', async () => {
    const { service, store } = setupStore(LIMITED_BOARD_SEED);
    await store.load();
    service.editElsewhere({ cardId: 'k-a', title: 'Papel reciclado' });
    service.failNext({ method: 'viewCard', failure: { kind: 'network' } });

    const outcome = await store.send({
      kind: 'edit-card',
      cardId: 'k-a',
      title: 'Papel A4',
    });

    expect(outcome.kind).toBe('refused');
    expect(titlesIn({ board: store.snapshot().board, laneId: 'todo' })[0]).toBe(
      'Papel',
    );
  });

  it('termina a espera na hora quando não há envio', async () => {
    const { store } = setupStore(LIMITED_BOARD_SEED);

    await expect(store.flush()).resolves.toBeUndefined();
  });

  it('relê os cards do acompanhamento um de cada vez, na ordem pedida', async () => {
    const { service, store } = setupStore({
      ...LIMITED_BOARD_SEED,
      columns: [
        {
          id: 'todo',
          name: 'A fazer',
          cards: [
            { id: 'k-a', title: 'Papel', parentId: 'k-b' },
            { id: 'k-b', title: 'Toner' },
            { id: 'k-c', title: 'Caneta' },
          ],
        },
      ],
    });
    await store.load();
    const original = service.cards.viewCard;
    const reread: string[] = [];
    let running = 0;
    let peak = 0;
    vi.spyOn(service.cards, 'viewCard').mockImplementation(async (viewing) => {
      running += 1;
      peak = Math.max(peak, running);
      const result = await original(viewing);
      reread.push(viewing.cardId);
      running -= 1;
      return result;
    });

    await store.send({ kind: 'parent', cardId: 'k-a', parentId: 'k-c' });

    expect(reread).toEqual(['k-b', 'k-c']);
    expect(peak).toBe(1);
  });
});
