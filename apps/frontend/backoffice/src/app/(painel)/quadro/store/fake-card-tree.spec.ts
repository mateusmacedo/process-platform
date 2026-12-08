import {
  boardWithTodo,
  OTHER_BOARD_SEED,
  WORKSPACE_ID,
} from './command-store-test-kit';
import { failureOf, ON_BOARD, setupFake } from './fake-service-test-kit';

describe('árvore, arquivo e cópia do serviço simulado', () => {
  const FAMILY = boardWithTodo([
    { id: 'k-a', title: 'Pai' },
    { id: 'k-b', title: 'Filho', parentId: 'k-a' },
    { id: 'k-c', title: 'Neto', parentId: 'k-b' },
    { id: 'k-d', title: 'Solto' },
  ]);

  it('arquiva o card com os descendentes e restaura com os que saíram junto', async () => {
    const { service, key, onCard } = setupFake(FAMILY);

    const archived = await service.cards.archiveCard({
      ...onCard('k-a'),
      ...key(),
    });
    const child = await service.cards.viewCard(onCard('k-c'));
    const loose = await service.cards.viewCard(onCard('k-d'));
    const restored = await service.cards.restoreCard({
      ...onCard('k-a'),
      ...key(),
    });
    const after = await service.cards.viewCard(onCard('k-c'));

    expect(archived.ok && archived.value.archived?.rootId).toBe('k-a');
    expect(child.ok && child.value.archived?.rootId).toBe('k-a');
    expect(loose.ok && loose.value.archived).toBeNull();
    expect(restored.ok && restored.value.archived).toBeNull();
    expect(after.ok && after.value.archived).toBeNull();
  });

  it('recusa arquivar o card já arquivado e restaurar o que saiu junto com outro', async () => {
    const { service, key, onCard } = setupFake(FAMILY);
    await service.cards.archiveCard({ ...onCard('k-a'), ...key() });

    const again = await service.cards.archiveCard({
      ...onCard('k-a'),
      ...key(),
    });
    const notRoot = await service.cards.restoreCard({
      ...onCard('k-b'),
      ...key(),
    });

    expect(failureOf(again)).toMatchObject({ status: 409 });
    expect(failureOf(notRoot)).toMatchObject({ status: 409 });
  });

  it('copia o card com os descendentes, logo abaixo dos originais, marca só o título da raiz, e a cópia do filho aponta para a cópia do pai', async () => {
    const { service, key, onCard } = setupFake(FAMILY);

    const copy = await service.cards.copyCard({ ...onCard('k-a'), ...key() });
    const list = await service.cards.listCards({
      ...ON_BOARD,
      columnId: 'todo',
    });

    const titles = list.ok ? list.value.items.map((card) => card.title) : [];
    const copyId = copy.ok ? copy.value.id : '';
    expect(titles).toEqual([
      'Pai',
      'Pai (cópia)',
      'Filho',
      'Filho',
      'Neto',
      'Neto',
      'Solto',
    ]);
    expect(copy.ok && copy.value.parentId).toBeNull();
    expect(copy.ok && copy.value.children.total).toBe(1);
    const copies = list.ok
      ? list.value.items.filter((card) => card.parentId === copyId)
      : [];
    expect(copies.map((card) => card.title)).toEqual(['Filho']);
  });

  it('copia o card filho para o mesmo pai, e leva os campos, as etiquetas e o checklist', async () => {
    const { service, key, onCard } = setupFake(
      boardWithTodo([
        { id: 'k-a', title: 'Pai' },
        {
          id: 'k-b',
          title: 'Filho',
          parentId: 'k-a',
          typeId: 't-order',
          fields: { valor: 3 },
          labelIds: ['l-1'],
          checklist: [{ id: 'i-1', text: 'Cotar', done: true }],
        },
      ]),
    );

    const copy = await service.cards.copyCard({ ...onCard('k-b'), ...key() });

    expect(copy).toMatchObject({
      ok: true,
      value: {
        title: 'Filho (cópia)',
        parentId: 'k-a',
        typeId: 't-order',
        fields: { valor: 3 },
        labelIds: ['l-1'],
        checklist: [{ id: 'i-1', text: 'Cotar', done: true }],
        revision: 1,
      },
    });
  });

  it('recusa copiar o card arquivado', async () => {
    const { service, key, onCard } = setupFake(FAMILY);
    await service.cards.archiveCard({ ...onCard('k-d'), ...key() });

    const copy = await service.cards.copyCard({ ...onCard('k-d'), ...key() });

    expect(failureOf(copy)).toMatchObject({ status: 409 });
  });

  it('lista o arquivo do mais recente ao mais antigo, só os cards escolhidos, em páginas', async () => {
    const { service, key, onCard } = setupFake(FAMILY);
    await service.cards.archiveCard({ ...onCard('k-d'), ...key() });
    await service.cards.archiveCard({ ...onCard('k-a'), ...key() });
    service.setPageSize(1);

    const first = await service.cards.listArchive(ON_BOARD);
    const second = await service.cards.listArchive({
      ...ON_BOARD,
      cursor: '1',
    });

    expect(first.ok && first.value.items.map((card) => card.id)).toEqual([
      'k-a',
    ]);
    expect(first.ok && first.value.nextCursor).toBe('1');
    expect(second.ok && second.value.items.map((card) => card.id)).toEqual([
      'k-d',
    ]);
    expect(second.ok && second.value.nextCursor).toBeNull();
  });

  it('recusa trocar o pai por um card de fora do quadro ou por um descendente, e o bloqueio por card de fora', async () => {
    const { service, key, onCard } = setupFake(FAMILY);

    const outside = await service.cards.chooseParent({
      ...onCard('k-a'),
      ...key(),
      parentId: 'k-9',
    });
    const cycle = await service.cards.chooseParent({
      ...onCard('k-a'),
      ...key(),
      parentId: 'k-c',
    });
    const blocker = await service.cards.chooseBlocker({
      ...onCard('k-a'),
      ...key(),
      blockerId: 'k-9',
      on: true,
    });

    expect(failureOf(outside)).toMatchObject({ status: 404 });
    expect(failureOf(cycle)).toMatchObject({ status: 409 });
    expect(failureOf(blocker)).toMatchObject({ status: 404 });
  });

  it('relaciona os dois cards nas duas pontas e desfaz nas duas', async () => {
    const { service, key, onCard } = setupFake();
    service.seed(OTHER_BOARD_SEED);

    await service.cards.chooseRelation({
      ...onCard('k-a'),
      ...key(),
      relatedCardId: 'k-x',
      on: true,
    });
    const both = [
      await service.cards.viewCard(onCard('k-a')),
      await service.cards.viewCard(onCard('k-x')),
    ];
    await service.cards.chooseRelation({
      ...onCard('k-x'),
      ...key(),
      relatedCardId: 'k-a',
      on: false,
    });
    const none = [
      await service.cards.viewCard(onCard('k-a')),
      await service.cards.viewCard(onCard('k-x')),
    ];

    expect(both.map((card) => card.ok && card.value.relatedCardIds)).toEqual([
      ['k-x'],
      ['k-a'],
    ]);
    expect(none.map((card) => card.ok && card.value.relatedCardIds)).toEqual([
      [],
      [],
    ]);
  });

  it('deixa de listar a relação cuja outra ponta saiu do serviço com o quadro', async () => {
    const { service, key, onCard } = setupFake();
    service.seed(OTHER_BOARD_SEED);
    await service.cards.chooseRelation({
      ...onCard('k-a'),
      ...key(),
      relatedCardId: 'k-x',
      on: true,
    });
    await service.cards.archiveCard({ ...onCard('k-x'), ...key() });
    await service.board.removeBoard({
      workspaceId: WORKSPACE_ID,
      boardId: 'b-2',
      ...key(),
    });

    const relations = await service.cards.listRelations(onCard('k-a'));

    expect(relations).toEqual({ ok: true, value: [] });
  });

  it('recusa relacionar com card que não existe e lista só as relações que ainda existem', async () => {
    const { service, key, onCard } = setupFake();

    const unknown = await service.cards.chooseRelation({
      ...onCard('k-a'),
      ...key(),
      relatedCardId: 'k-9',
      on: true,
    });
    const relations = await service.cards.listRelations(onCard('k-a'));

    expect(failureOf(unknown)).toMatchObject({ status: 404 });
    expect(relations).toEqual({ ok: true, value: [] });
  });
});
