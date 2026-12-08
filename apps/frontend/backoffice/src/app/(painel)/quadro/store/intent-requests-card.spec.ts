import {
  boardWithTodo,
  cardOnScreen,
  idsIn,
  loadedStore,
  methodsSince,
} from './command-store-test-kit';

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
    expect(idsIn({ board, laneId: 'doing' })).toEqual(['k-d', childId]);
    expect(cardOnScreen({ board, cardId: childId as string })?.parentId).toBe(
      'k-a',
    );
    expect(cardOnScreen({ board, cardId: 'k-a' })?.children).toEqual({
      total: 1,
      done: 0,
    });
    expect(methodsSince({ service, after: before })).toEqual([
      'createCard',
      'viewCard',
    ]);
  });

  it('cria o card sem pai sem reler nenhum outro', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    await store.send({ kind: 'add-card', columnId: 'done', title: 'Mesa' });

    expect(methodsSince({ service, after: before })).toEqual(['createCard']);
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
    expect(idsIn({ board: store.snapshot().board, laneId: 'done' })).toEqual(
      [],
    );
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

    expect(idsIn({ board: store.snapshot().board, laneId: 'done' })).toEqual([
      'k-b',
    ]);
    expect(methodsSince({ service, after: before })).toEqual([
      'moveCard',
      'viewCard',
    ]);
  });

  it('move o card sem pai sem reler nenhum outro', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    await store.send({ kind: 'move-card', cardId: 'k-a', columnId: 'done' });

    expect(methodsSince({ service, after: before })).toEqual(['moveCard']);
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

    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.fields,
    ).toEqual({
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

    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.fields,
    ).toEqual({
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
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })?.fields,
    ).toEqual({
      valor: 10,
    });
  });
});
