import {
  BOARD_SEED,
  boardWithTodo,
  WORKSPACE_ID,
} from './command-store-test-kit';
import { failureOf, ON_BOARD, setupFake } from './fake-service-test-kit';

describe('cards do serviço simulado: leitura, criação, edição e movimento', () => {
  it('conta os filhos do card e os que estão na coluna de conclusão', async () => {
    const { service, key, onCard } = setupFake(
      boardWithTodo([
        { id: 'k-a', title: 'Pai' },
        { id: 'k-b', title: 'Filho 1', parentId: 'k-a' },
        { id: 'k-c', title: 'Filho 2', parentId: 'k-a' },
      ]),
    );
    await service.board.chooseDoneColumn({
      ...ON_BOARD,
      ...key(),
      columnId: 'done',
    });
    await service.cards.moveCard({
      ...onCard('k-c'),
      ...key(),
      columnId: 'done',
    });

    const parent = await service.cards.viewCard(onCard('k-a'));

    expect(parent.ok && parent.value.children).toEqual({ total: 2, done: 1 });
  });

  it('recusa criar o card na coluna cheia sob limite rígido', async () => {
    const { service, key } = setupFake({
      ...BOARD_SEED,
      columns: [
        {
          id: 'full',
          name: 'Cheia',
          wip: { limit: 1, strict: true },
          cards: [{ id: 'k-1', title: 'Um' }],
        },
      ],
    });

    const created = await service.cards.createCard({
      ...ON_BOARD,
      ...key(),
      columnId: 'full',
      title: 'Dois',
    });

    expect(failureOf(created)).toMatchObject({
      status: 409,
      problem: { type: 'column_wip_limit' },
    });
  });

  it('recusa criar o card filho de um pai que não existe', async () => {
    const { service, key } = setupFake();

    const created = await service.cards.createCard({
      ...ON_BOARD,
      ...key(),
      columnId: 'todo',
      title: 'Órfão',
      parentId: 'k-9',
    });

    expect(failureOf(created)).toMatchObject({ status: 404 });
  });

  it('recusa o 412 da edição com a revisão velha e o 422 dos campos obrigatórios sem valor', async () => {
    const { service, key } = setupFake(
      boardWithTodo([
        { id: 'k-a', title: 'Papel', typeId: 't-order', fields: { valor: 1 } },
      ]),
    );

    const stale = await service.cards.editCard({
      workspaceId: WORKSPACE_ID,
      cardId: 'k-a',
      ...key(),
      title: 'X',
      revision: 9,
    });
    const missing = await service.cards.editCard({
      workspaceId: WORKSPACE_ID,
      cardId: 'k-a',
      ...key(),
      fields: { valor: null },
      revision: 1,
    });

    expect(failureOf(stale)).toMatchObject({ status: 412 });
    expect(failureOf(missing)).toMatchObject({
      status: 422,
      problem: {
        type: 'invalid_card_fields',
        fields: [{ name: 'valor', message: 'campo obrigatório' }],
      },
    });
  });

  it('edita a descrição, e a tira com null', async () => {
    const { service, key, onCard } = setupFake();

    await service.cards.editCard({
      ...onCard('k-a'),
      ...key(),
      description: 'Resma',
      revision: 1,
    });
    const cleared = await service.cards.editCard({
      ...onCard('k-a'),
      ...key(),
      description: null,
      revision: 2,
    });

    expect(cleared).toMatchObject({ ok: true, value: { description: '' } });
  });

  it('recusa mover o card para a coluna cheia, para a travada e para a que não existe', async () => {
    const { service, key, onCard } = setupFake({
      ...BOARD_SEED,
      columns: [
        {
          id: 'a',
          name: 'A',
          cards: [{ id: 'k-1', title: 'Um' }],
        },
        {
          id: 'full',
          name: 'Cheia',
          wip: { limit: 1, strict: true },
          cards: [{ id: 'k-2', title: 'Dois' }],
        },
        { id: 'locked', name: 'Travada', locked: true },
      ],
    });

    const toFull = await service.cards.moveCard({
      ...onCard('k-1'),
      ...key(),
      columnId: 'full',
    });
    const toLocked = await service.cards.moveCard({
      ...onCard('k-1'),
      ...key(),
      columnId: 'locked',
    });
    const toNowhere = await service.cards.moveCard({
      ...onCard('k-1'),
      ...key(),
      columnId: 'nenhuma',
    });

    expect(failureOf(toFull)).toMatchObject({
      problem: { type: 'column_wip_limit' },
    });
    expect(failureOf(toLocked)).toMatchObject({
      problem: { type: 'column_locked' },
    });
    expect(failureOf(toNowhere)).toMatchObject({ status: 404 });
  });
});
