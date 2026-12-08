import {
  cardTreeIds,
  withKnownCard,
  withLanePage,
  withoutCards,
} from './service-cards';
import { boardOf, cardData, idsOf, lane } from './service-cards-test-data';

describe('withKnownCard', () => {
  const board = boardOf(lane({ id: 'todo', cards: [{}, {}], cardCount: 2 }));

  it('relê o card que já está na tela, no lugar dele', () => {
    const next = withKnownCard({
      board,
      card: cardData({ id: 'todo-0', columnId: 'todo', title: 'Novo título' }),
    });

    expect(next.lanes[0].cards[0].title).toBe('Novo título');
    expect(next.lanes[0].cards).toHaveLength(2);
  });

  it('deixa o quadro como está quando o card não está na tela', () => {
    const next = withKnownCard({
      board,
      card: cardData({ id: 'outro', columnId: 'todo' }),
    });

    expect(next).toBe(board);
  });
});

describe('cardTreeIds', () => {
  it('junta o card e os descendentes que estão na tela, em qualquer coluna e profundidade', () => {
    const board = boardOf(
      lane({
        id: 'todo',
        cards: [
          { id: 'a' },
          { id: 'b', parentId: 'a' },
          { id: 'solto' },
          { id: 'neto', parentId: 'b' },
        ],
      }),
      lane({
        id: 'done',
        cards: [
          { id: 'c', parentId: 'a' },
          { id: 'outro', parentId: 'solto' },
        ],
      }),
    );

    expect([...cardTreeIds({ board, cardId: 'a' })].sort()).toEqual([
      'a',
      'b',
      'c',
      'neto',
    ]);
  });

  it('devolve só o card quando ele não tem filhos', () => {
    const board = boardOf(
      lane({ id: 'todo', cards: [{ id: 'a' }, { id: 'b' }] }),
    );

    expect([...cardTreeIds({ board, cardId: 'a' })]).toEqual(['a']);
  });
});

describe('withoutCards', () => {
  it('tira os cards da tela e da contagem das colunas deles', () => {
    const board = boardOf(
      lane({
        id: 'todo',
        cards: [{ id: 'a' }, { id: 'b' }, { id: 'c' }],
        cardCount: 3,
      }),
      lane({ id: 'done', cards: [{ id: 'd' }], cardCount: 1 }),
    );

    const next = withoutCards({ board, ids: new Set(['a', 'c']) });

    expect(idsOf({ board: next, laneId: 'todo' })).toEqual(['b']);
    expect(next.lanes[0].cardCount).toBe(1);
    expect(next.lanes[1]).toBe(board.lanes[1]);
  });

  it('não deixa a contagem abaixo de zero nem inventa contagem onde não há', () => {
    const board = boardOf(
      lane({ id: 'todo', cards: [{ id: 'a' }, { id: 'b' }], cardCount: 1 }),
      lane({ id: 'done', cards: [{ id: 'd' }] }),
    );

    const next = withoutCards({ board, ids: new Set(['a', 'b', 'd']) });

    expect(next.lanes[0].cardCount).toBe(0);
    expect(next.lanes[1].cardCount).toBeUndefined();
  });
});

describe('withLanePage', () => {
  it('guarda só a situação da leitura quando a página falhou', () => {
    const board = boardOf(
      lane({ id: 'todo', cards: [{ id: 'a' }] }),
      lane({ id: 'done', cards: [] }),
    );

    const next = withLanePage({
      board,
      columnId: 'todo',
      cards: [],
      page: { kind: 'failed', message: 'Sem rede.' },
    });

    expect(idsOf({ board: next, laneId: 'todo' })).toEqual(['a']);
    expect(next.lanes[0].page).toEqual({
      kind: 'failed',
      message: 'Sem rede.',
    });
    expect(next.lanes[1]).toBe(board.lanes[1]);
  });

  it('soma os cards da página lidos do serviço', () => {
    const board = boardOf(lane({ id: 'todo', cards: [{ id: 'a' }] }));

    const next = withLanePage({
      board,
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
