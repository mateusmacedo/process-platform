import { succeeded } from '@/shared/api/api-result';

import {
  boardWithTodo,
  loadedStore,
  methods,
  OTHER_BOARD_SEED,
  WORKSPACE_ID,
} from './command-store-test-kit';

describe('readings.archive', () => {
  it('lê o arquivo do mais recente ao mais antigo, uma entrada por card escolhido', async () => {
    const { store } = await loadedStore();
    await store.send({ kind: 'archive-card', cardId: 'k-a' });
    await store.send({ kind: 'archive-card', cardId: 'k-b' });

    const read = await store.readings.archive();

    expect(read).toEqual({
      ok: true,
      value: {
        nextCursor: null,
        items: [
          {
            id: 'k-b',
            archivedAt: expect.any(String),
            cards: [
              {
                card: expect.objectContaining({ id: 'k-b', title: 'Toner' }),
                laneId: 'todo',
              },
            ],
          },
          expect.objectContaining({ id: 'k-a' }),
        ],
      },
    });
  });

  it('lê o arquivo em páginas, com o cursor da seguinte', async () => {
    const { service, store } = await loadedStore();
    await store.send({ kind: 'archive-card', cardId: 'k-a' });
    await store.send({ kind: 'archive-card', cardId: 'k-b' });
    service.setPageSize(1);

    const first = await store.readings.archive();
    const second = await store.readings.archive('1');

    expect(first.ok && first.value.items.map((entry) => entry.id)).toEqual([
      'k-b',
    ]);
    expect(first.ok && first.value.nextCursor).toBe('1');
    expect(second.ok && second.value.items.map((entry) => entry.id)).toEqual([
      'k-a',
    ]);
    expect(second.ok && second.value.nextCursor).toBeNull();
  });

  it('não traz o descendente que saiu junto com o card escolhido', async () => {
    const { store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Pai' },
        { id: 'k-b', title: 'Filho', parentId: 'k-a' },
      ]),
    );
    await store.send({ kind: 'archive-card', cardId: 'k-a' });

    const read = await store.readings.archive();

    expect(read.ok && read.value.items.map((entry) => entry.id)).toEqual([
      'k-a',
    ]);
  });

  it('lê como vazia a data de arquivamento que o serviço não informou', async () => {
    const { service, store } = await loadedStore();
    const card = await service.cards.viewCard({
      workspaceId: WORKSPACE_ID,
      cardId: 'k-a',
    });
    vi.spyOn(service.cards, 'listArchive').mockResolvedValueOnce(
      succeeded({ items: card.ok ? [card.value] : [], nextCursor: null }),
    );

    const read = await store.readings.archive();

    expect(read.ok && read.value.items[0].archivedAt).toBe('');
  });

  it('devolve o texto da falha da leitura', async () => {
    const { service, store } = await loadedStore();
    service.failNext({ method: 'listArchive', failure: { kind: 'server' } });

    const read = await store.readings.archive();

    expect(read).toEqual({
      ok: false,
      message: expect.stringContaining('problema'),
    });
  });
});

describe('readings.relations', () => {
  it('lê a outra ponta da relação como está agora, inclusive se foi arquivada', async () => {
    const { service, store } = await loadedStore();
    service.seed(OTHER_BOARD_SEED);
    await store.send({
      kind: 'relation',
      cardId: 'k-a',
      relatedCardId: 'k-x',
      on: true,
    });

    const open = await store.readings.relations('k-a');
    await service.cards.archiveCard({
      workspaceId: WORKSPACE_ID,
      cardId: 'k-x',
      idempotencyKey: 'por-fora',
    });
    const archived = await store.readings.relations('k-a');

    expect(open).toEqual({
      ok: true,
      value: [
        {
          boardId: 'b-2',
          boardName: 'Operação',
          cardId: 'k-x',
          key: expect.stringMatching(/^OP-\d+$/),
          title: 'Pedido externo',
          archived: false,
        },
      ],
    });
    expect(archived.ok && archived.value[0].archived).toBe(true);
  });

  it('devolve o texto da falha da leitura', async () => {
    const { service, store } = await loadedStore();
    service.failNext({ method: 'listRelations', failure: { kind: 'network' } });

    const read = await store.readings.relations('k-a');

    expect(read.ok).toBe(false);
    expect(methods(service).at(-1)).toBe('listRelations');
  });
});
