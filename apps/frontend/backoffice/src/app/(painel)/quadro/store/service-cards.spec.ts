import type { CardData } from '@/shared/api/board-contract';

import type { Board, BoardCard, BoardLane } from '../model/board';
import { runningCard, runOf } from '../model/process-test-data';
import {
  cardFromService,
  cardTreeIds,
  withCard,
  withCardPlaced,
  withKnownCard,
  withLanePage,
  withoutCards,
} from './service-cards';

function cardData(overrides: Partial<CardData> = {}): CardData {
  return {
    id: 'k-1',
    boardId: 'b-1',
    columnId: 'todo',
    number: 1,
    code: 'CP-1',
    title: 'Papel',
    description: '',
    typeId: null,
    fields: {},
    labelIds: [],
    dueDate: null,
    dueDone: false,
    checklist: [],
    assigneeId: null,
    attachmentCount: 0,
    parentId: null,
    blockedBy: [],
    relatedCardIds: [],
    children: { total: 0, done: 0 },
    archived: null,
    legacyProcess: null,
    legacyStepOf: null,
    revision: 1,
    ...overrides,
  };
}

function lane(
  id: string,
  cards: readonly Partial<BoardCard>[],
  cardCount?: number,
): BoardLane {
  return {
    id,
    title: id,
    cards: cards.map((card, index) => ({
      id: `${id}-${index}`,
      title: `Card ${index}`,
      ...card,
    })),
    cardCount,
  };
}

function boardOf(...lanes: BoardLane[]): Board {
  return {
    lanes,
    archive: [],
    labels: [],
    nextNumber: 1,
    config: { keyPrefix: 'CP' },
  };
}

function idsOf(board: Board, laneId: string): string[] {
  return board.lanes
    .find((item) => item.id === laneId)
    ?.cards.map((card) => card.id) as string[];
}

describe('cardFromService', () => {
  it('traz o que o serviço sabe do card, com a execução e a etapa lidas dos campos de transição', () => {
    const run = JSON.parse(JSON.stringify(runOf(runningCard({ id: 'k-1' }))));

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
        legacyProcess: run,
        legacyStepOf: { cardId: 'k-5', tokenId: 'token-1' },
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
      process: run,
      stepOf: { cardId: 'k-5', tokenId: 'token-1' },
    });
  });

  it('deixa de fora o que veio vazio, nulo ou fora do formato', () => {
    const card = cardFromService(
      cardData({
        fields: { lista: [1], objeto: {}, valor: 3 },
        legacyProcess: { definitionId: '' },
        legacyStepOf: { cardId: 'k-5' },
      }),
    );

    expect(card).toMatchObject({
      description: undefined,
      dueDate: undefined,
      assigneeId: undefined,
      typeId: undefined,
      parentId: undefined,
      fields: { valor: 3 },
      process: undefined,
      stepOf: undefined,
    });
  });
});

describe('withCardPlaced', () => {
  const board = boardOf(lane('todo', [{}, {}, {}], 3), lane('done', [{}], 1));

  it('põe o card logo depois de outro da coluna', () => {
    const next = withCardPlaced(board, {
      card: { id: 'x', title: 'Novo' },
      laneId: 'todo',
      placement: { kind: 'after', cardId: 'todo-0' },
    });

    expect(idsOf(next, 'todo')).toEqual(['todo-0', 'x', 'todo-1', 'todo-2']);
    expect(next.lanes[0].cardCount).toBe(4);
  });

  it('põe no fim o card pedido depois de um card que não está na coluna', () => {
    const next = withCardPlaced(board, {
      card: { id: 'x', title: 'Novo' },
      laneId: 'done',
      placement: { kind: 'after', cardId: 'nenhum' },
    });

    expect(idsOf(next, 'done')).toEqual(['done-0', 'x']);
  });

  it('tira o card da coluna de onde ele saiu e acerta as duas contagens', () => {
    const next = withCardPlaced(board, {
      card: { id: 'todo-1', title: 'Card 1' },
      laneId: 'done',
      placement: { kind: 'end' },
    });

    expect(idsOf(next, 'todo')).toEqual(['todo-0', 'todo-2']);
    expect(idsOf(next, 'done')).toEqual(['done-0', 'todo-1']);
    expect(next.lanes.map((item) => item.cardCount)).toEqual([2, 2]);
  });

  it('mantém a posição do card que só é relido na mesma coluna', () => {
    const next = withCard(
      board,
      cardData({ id: 'todo-1', columnId: 'todo', title: 'Relido' }),
      { kind: 'keep' },
    );

    expect(idsOf(next, 'todo')).toEqual(['todo-0', 'todo-1', 'todo-2']);
    expect(next.lanes[0].cards[1].title).toBe('Relido');
    expect(next.lanes[0].cardCount).toBe(3);
  });
});

describe('withKnownCard', () => {
  const board = boardOf(lane('todo', [{}, {}], 2));

  it('relê o card que já está na tela, no lugar dele', () => {
    const next = withKnownCard(
      board,
      cardData({ id: 'todo-0', columnId: 'todo', title: 'Novo título' }),
    );

    expect(next.lanes[0].cards[0].title).toBe('Novo título');
    expect(next.lanes[0].cards).toHaveLength(2);
  });

  it('deixa o quadro como está quando o card não está na tela', () => {
    const next = withKnownCard(
      board,
      cardData({ id: 'outro', columnId: 'todo' }),
    );

    expect(next).toBe(board);
  });
});

describe('cardTreeIds', () => {
  it('junta o card e os descendentes que estão na tela, em qualquer coluna e profundidade', () => {
    const board = boardOf(
      lane('todo', [
        { id: 'a' },
        { id: 'b', parentId: 'a' },
        { id: 'solto' },
        { id: 'neto', parentId: 'b' },
      ]),
      lane('done', [
        { id: 'c', parentId: 'a' },
        { id: 'outro', parentId: 'solto' },
      ]),
    );

    expect([...cardTreeIds(board, 'a')].sort()).toEqual([
      'a',
      'b',
      'c',
      'neto',
    ]);
  });

  it('devolve só o card quando ele não tem filhos', () => {
    const board = boardOf(lane('todo', [{ id: 'a' }, { id: 'b' }]));

    expect([...cardTreeIds(board, 'a')]).toEqual(['a']);
  });
});

describe('withoutCards', () => {
  it('tira os cards da tela e da contagem das colunas deles', () => {
    const board = boardOf(
      lane('todo', [{ id: 'a' }, { id: 'b' }, { id: 'c' }], 3),
      lane('done', [{ id: 'd' }], 1),
    );

    const next = withoutCards(board, new Set(['a', 'c']));

    expect(idsOf(next, 'todo')).toEqual(['b']);
    expect(next.lanes[0].cardCount).toBe(1);
    expect(next.lanes[1]).toBe(board.lanes[1]);
  });

  it('não deixa a contagem abaixo de zero nem inventa contagem onde não há', () => {
    const board = boardOf(
      lane('todo', [{ id: 'a' }, { id: 'b' }], 1),
      lane('done', [{ id: 'd' }]),
    );

    const next = withoutCards(board, new Set(['a', 'b', 'd']));

    expect(next.lanes[0].cardCount).toBe(0);
    expect(next.lanes[1].cardCount).toBeUndefined();
  });
});

describe('withLanePage', () => {
  it('guarda só a situação da leitura quando a página falhou', () => {
    const board = boardOf(lane('todo', [{ id: 'a' }]), lane('done', []));

    const next = withLanePage(board, {
      columnId: 'todo',
      cards: [],
      page: { kind: 'failed', message: 'Sem rede.' },
    });

    expect(idsOf(next, 'todo')).toEqual(['a']);
    expect(next.lanes[0].page).toEqual({
      kind: 'failed',
      message: 'Sem rede.',
    });
    expect(next.lanes[1]).toBe(board.lanes[1]);
  });

  it('soma os cards da página lidos do serviço', () => {
    const board = boardOf(lane('todo', [{ id: 'a' }]));

    const next = withLanePage(board, {
      columnId: 'todo',
      cards: [cardData({ id: 'b', title: 'Lido' })],
      page: { kind: 'ready', hasMore: true },
    });

    expect(next.lanes[0].cards.map((card) => card.title)).toEqual([
      'Card 0',
      'Lido',
    ]);
    expect(next.lanes[0].page).toEqual({ kind: 'ready', hasMore: true });
  });
});
