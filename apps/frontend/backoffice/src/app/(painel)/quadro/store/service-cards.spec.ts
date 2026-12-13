import { cardFromService, withCard, withCardPlaced } from './service-cards';
import { boardOf, cardData, idsOf, lane } from './service-cards-test-data';

describe('cardFromService', () => {
  it('traz o que o serviço sabe do card, com a execução reservada e a etapa delegada', () => {
    const card = cardFromService(
      cardData({
        description: 'A4',
        number: 7,
        labelIds: ['l-1'],
        dueDate: '2026-12-10',
        dueDone: true,
        checklist: [{ id: 'i-1', text: 'Cotar', done: false }],
        assigneeId: 'p-1',
        typeId: 't-order',
        parentId: 'k-0',
        blockedBy: ['k-2'],
        fields: { valor: 10, nota: 'ok', urgente: false },
        children: { total: 2, done: 1 },
        relatedCardIds: ['k-9'],
        attachmentCount: 3,
        runId: 'run-1',
        startPending: true,
        delegatedTaskId: 'run-0.a-1',
      }),
    );

    expect(card).toEqual({
      id: 'k-1',
      title: 'Papel',
      description: 'A4',
      number: 7,
      labelIds: ['l-1'],
      dueDate: '2026-12-10',
      dueDone: true,
      checklist: [{ id: 'i-1', text: 'Cotar', done: false }],
      assigneeId: 'p-1',
      typeId: 't-order',
      parentId: 'k-0',
      blockedBy: ['k-2'],
      fields: { valor: 10, nota: 'ok', urgente: false },
      children: { total: 2, done: 1 },
      relatedCardIds: ['k-9'],
      attachmentCount: 3,
      run: { runId: 'run-1', startPending: true },
      delegatedTaskId: 'run-0.a-1',
    });
  });

  it('deixa de fora o que veio vazio, nulo ou fora do formato', () => {
    const card = cardFromService(
      cardData({
        fields: { lista: [1], objeto: {}, valor: 3 },
      }),
    );

    expect(card).toMatchObject({
      description: undefined,
      dueDate: undefined,
      assigneeId: undefined,
      typeId: undefined,
      parentId: undefined,
      fields: { valor: 3 },
      run: undefined,
      delegatedTaskId: undefined,
      capacityWait: undefined,
    });
  });

  it('traz a espera por vaga na coluna do marco', () => {
    const wait = {
      columnId: 'doing',
      milestone: 'Em análise',
      runId: 'run-1',
      since: '2026-12-12T10:00:00Z',
      deadline: '2026-12-13T10:00:00Z',
      state: 'waiting' as const,
    };

    const card = cardFromService(
      cardData({ runId: 'run-1', capacityWait: wait }),
    );

    expect(card.capacityWait).toEqual(wait);
  });
});

describe('withCardPlaced', () => {
  const board = boardOf(
    lane({ id: 'todo', cards: [{}, {}, {}], cardCount: 3 }),
    lane({ id: 'done', cards: [{}], cardCount: 1 }),
  );

  it('põe o card logo depois de outro da coluna', () => {
    const next = withCardPlaced({
      board,
      card: { id: 'x', title: 'Novo' },
      laneId: 'todo',
      placement: { kind: 'after', cardId: 'todo-0' },
    });

    expect(idsOf({ board: next, laneId: 'todo' })).toEqual([
      'todo-0',
      'x',
      'todo-1',
      'todo-2',
    ]);
    expect(next.lanes[0].cardCount).toBe(4);
  });

  it('põe no fim o card pedido depois de um card que não está na coluna', () => {
    const next = withCardPlaced({
      board,
      card: { id: 'x', title: 'Novo' },
      laneId: 'done',
      placement: { kind: 'after', cardId: 'nenhum' },
    });

    expect(idsOf({ board: next, laneId: 'done' })).toEqual(['done-0', 'x']);
  });

  it('tira o card da coluna de onde ele saiu e acerta as duas contagens', () => {
    const next = withCardPlaced({
      board,
      card: { id: 'todo-1', title: 'Card 1' },
      laneId: 'done',
      placement: { kind: 'end' },
    });

    expect(idsOf({ board: next, laneId: 'todo' })).toEqual([
      'todo-0',
      'todo-2',
    ]);
    expect(idsOf({ board: next, laneId: 'done' })).toEqual([
      'done-0',
      'todo-1',
    ]);
    expect(next.lanes.map((item) => item.cardCount)).toEqual([2, 2]);
  });

  it('mantém a posição do card que só é relido na mesma coluna', () => {
    const next = withCard({
      board,
      card: cardData({ id: 'todo-1', columnId: 'todo', title: 'Relido' }),
      placement: { kind: 'keep' },
    });

    expect(idsOf({ board: next, laneId: 'todo' })).toEqual([
      'todo-0',
      'todo-1',
      'todo-2',
    ]);
    expect(next.lanes[0].cards[1].title).toBe('Relido');
    expect(next.lanes[0].cardCount).toBe(3);
  });
});
