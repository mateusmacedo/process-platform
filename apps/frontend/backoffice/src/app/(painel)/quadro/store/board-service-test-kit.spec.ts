import { BOARD_SEED, WORKSPACE_ID } from './command-store-test-kit';
import { failureOf, ON_BOARD, setupFake } from './fake-service-test-kit';

describe('serviço simulado do quadro: sementes', () => {
  it('semeia o quadro só com o que o teste pediu e o padrão no resto', async () => {
    const { service } = setupFake({ id: 'b-3', name: 'Mínimo' });

    const view = await service.board.viewBoard({
      workspaceId: WORKSPACE_ID,
      boardId: 'b-3',
    });

    expect(view).toEqual({
      ok: true,
      value: expect.objectContaining({
        id: 'b-3',
        name: 'Mínimo',
        codePrefix: 'QD',
        rules: [],
        doneColumnId: null,
        labels: [],
        cardTypes: [],
        columns: [],
        legacyBindings: null,
        cardCount: 0,
        revision: 1,
      }),
    });
  });

  it('semeia as colunas, as etiquetas, os tipos e os cards, que numera em sequência', async () => {
    const { service } = setupFake({
      ...BOARD_SEED,
      columns: [
        {
          id: 'a',
          name: 'A',
          wip: { limit: 2, strict: true },
          locked: true,
          cards: [
            { id: 'k-1', title: 'Um' },
            { id: 'k-2', title: 'Dois' },
          ],
        },
        { id: 'b', name: 'B' },
      ],
    });

    const view = await service.board.viewBoard(ON_BOARD);
    const cards = await service.cards.listCards({ ...ON_BOARD, columnId: 'a' });

    expect(view.ok && view.value.columns).toEqual([
      expect.objectContaining({
        id: 'a',
        wip: { limit: 2, strict: true },
        hidden: false,
        locked: true,
        cardCount: 2,
      }),
      expect.objectContaining({ id: 'b', wip: null, locked: false }),
    ]);
    expect(view.ok && view.value.labels.map((label) => label.id)).toEqual([
      'l-1',
      'l-2',
    ]);
    expect(view.ok && view.value.cardTypes.map((type) => type.id)).toEqual([
      't-order',
      't-task',
    ]);
    expect(cards.ok && cards.value.items.map((card) => card.code)).toEqual([
      'CP-1',
      'CP-2',
    ]);
  });

  it('semeia o card com o pai, o tipo, os campos, as etiquetas e o checklist', async () => {
    const { service, onCard } = setupFake({
      ...BOARD_SEED,
      columns: [
        {
          id: 'a',
          name: 'A',
          cards: [
            { id: 'k-1', title: 'Pai' },
            {
              id: 'k-2',
              title: 'Filho',
              parentId: 'k-1',
              typeId: 't-order',
              fields: { valor: 3 },
              labelIds: ['l-1'],
              checklist: [{ id: 'i-1', text: 'Cotar', done: false }],
            },
          ],
        },
      ],
    });

    const child = await service.cards.viewCard(onCard('k-2'));

    expect(child).toMatchObject({
      ok: true,
      value: {
        parentId: 'k-1',
        typeId: 't-order',
        fields: { valor: 3 },
        labelIds: ['l-1'],
        checklist: [{ id: 'i-1', text: 'Cotar', done: false }],
      },
    });
  });
});

describe('serviço simulado do quadro: o que o teste muda por fora', () => {
  it('lê os membros do espaço que o teste semeou, trocando os anteriores', async () => {
    const { service } = setupFake();
    service.seedMembers([{ personId: 'p-2', name: 'Bia' }]);
    service.seedMembers([{ personId: 'p-3', name: 'Caio' }]);

    const people = await service.people.workspace(WORKSPACE_ID);

    expect(people).toEqual({
      ok: true,
      value: { members: [{ personId: 'p-3', name: 'Caio' }] },
    });
  });

  it('muda o card por fora, subindo a revisão, e ignora o card que não existe', async () => {
    const { service, onCard } = setupFake();

    service.editElsewhere({ cardId: 'k-a', title: 'Mudou' });
    service.editElsewhere({ cardId: 'k-9', title: 'Ninguém' });
    const card = await service.cards.viewCard(onCard('k-a'));

    expect(card).toMatchObject({
      ok: true,
      value: { title: 'Mudou', revision: 2 },
    });
  });

  it('troca o histórico semeado do card pelo da semente seguinte', async () => {
    const { service, onCard } = setupFake();
    service.seedActivity({
      cardId: 'k-a',
      entries: [{ type: 'card.created.v1' }],
    });
    service.seedActivity({
      cardId: 'k-a',
      entries: [{ type: 'card.retitled.v1' }, { type: 'card.archived.v1' }],
    });

    const activity = await service.cards.listActivity(onCard('k-a'));

    expect(
      activity.ok && activity.value.items.map((entry) => entry.type),
    ).toEqual(['card.retitled.v1', 'card.archived.v1']);
  });

  it('usa 20 itens por página até o teste mudar', async () => {
    const { service } = setupFake();

    const before = service.pageSize();
    service.setPageSize(3);

    expect(before).toBe(20);
    expect(service.pageSize()).toBe(3);
  });
});

describe('kit do serviço simulado', () => {
  it('devolve o erro só da resposta que falhou', async () => {
    const { service } = setupFake();

    const view = await service.board.viewBoard(ON_BOARD);
    const missing = await service.board.viewBoard({
      ...ON_BOARD,
      boardId: 'b-9',
    });

    expect(failureOf(view)).toBeUndefined();
    expect(failureOf(missing)).toMatchObject({ status: 404 });
  });
});
