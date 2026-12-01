import { withActivity } from './activity';
import { activityText } from './activity-text';
import type { Board } from './board';
import { createBoard } from './board-state';
import {
  cardTypeName,
  cardTypeOf,
  cardTypesOf,
  cardTypeUseCount,
  createCardType,
  DEFAULT_CARD_TYPE_NAME,
  nextCardTypeId,
  removeCardType,
  setCardType,
  updateCardType,
} from './card-types';
import { cardMatchesQuery, cardMatchesTypes, DEFAULT_TYPE_KEY } from './search';
import { toConfig, toLanes } from './stored-items';

const order = { id: 'order', name: 'Pedido', color: 'primary' } as const;
const asset = { id: 'asset', name: 'Patrimônio', color: 'success' } as const;

function boardWith(typeId?: string): Board {
  const board = createBoard({
    lanes: [
      {
        id: 'a',
        title: 'A',
        cards: [
          { id: 'x', title: 'Notebooks', typeId },
          { id: 'y', title: 'Cadeiras' },
        ],
      },
    ],
    archive: [
      {
        id: 'z',
        archivedAt: 'agora',
        cards: [
          { laneId: 'a', card: { id: 'z', title: 'Mesa', typeId: 'asset' } },
        ],
      },
    ],
  });
  return { ...board, config: { ...board.config, cardTypes: [order, asset] } };
}

const cardOf = (state: Board, index: number) => state.lanes[0]?.cards[index];

describe('tipos de card', () => {
  it('trata o card sem tipo, ou com tipo que saiu do catálogo, como do tipo padrão', () => {
    const types = [order];

    expect(cardTypeOf({ card: {}, types })).toBeUndefined();
    expect(cardTypeOf({ card: { typeId: 'gone' }, types })).toBeUndefined();
    expect(cardTypeOf({ card: { typeId: 'order' }, types })).toBe(order);
    expect(cardTypeName({ card: { typeId: 'gone' }, types })).toBe(
      DEFAULT_CARD_TYPE_NAME,
    );
    expect(cardTypesOf(createBoard({ lanes: [] }))).toEqual([]);
  });

  it('cria o tipo sem repetir nome, nem o do tipo padrão', () => {
    const board = createBoard({ lanes: [] });
    const id = nextCardTypeId([]);
    const created = createCardType({
      board,
      cardType: { id, name: '  Pedido ', color: 'primary' },
    });

    expect(id).toBe('type-1');
    expect(cardTypesOf(created)).toEqual([
      { id: 'type-1', name: 'Pedido', color: 'primary' },
    ]);
    for (const name of ['pedido', 'cartao', '  ']) {
      const again = createCardType({
        board: created,
        cardType: { id: 'type-2', name, color: 'info' },
      });
      expect(again).toBe(created);
    }
  });

  it('renomeia e troca a cor; nome vazio ou de outro tipo mantém o anterior', () => {
    const board = boardWith();

    const renamed = updateCardType({
      board,
      typeId: 'order',
      patch: { name: 'Pedido de compra', color: 'warning' },
    });
    expect(cardTypesOf(renamed)[0]).toEqual({
      id: 'order',
      name: 'Pedido de compra',
      color: 'warning',
    });
    expect(
      updateCardType({ board, typeId: 'order', patch: { name: 'patrimonio' } }),
    ).toBe(board);
    expect(
      updateCardType({ board, typeId: 'order', patch: { name: '' } }),
    ).toBe(board);
    expect(
      updateCardType({ board, typeId: 'gone', patch: { name: 'X' } }),
    ).toBe(board);
  });

  it('só exclui o tipo que nenhum card usa, contando os arquivados', () => {
    const board = boardWith('order');

    expect(cardTypeUseCount({ board, typeId: 'order' })).toBe(1);
    expect(cardTypeUseCount({ board, typeId: 'asset' })).toBe(1);
    expect(removeCardType({ board, typeId: 'order' })).toBe(board);
    expect(removeCardType({ board, typeId: 'asset' })).toBe(board);
    expect(removeCardType({ board, typeId: 'gone' })).toBe(board);

    const free = boardWith();
    const withoutOrder = removeCardType({ board: free, typeId: 'order' });
    expect(cardTypesOf(withoutOrder)).toEqual([asset]);
    const onlyOrder = { ...free, archive: [] };
    const empty = removeCardType({
      board: removeCardType({ board: onlyOrder, typeId: 'asset' }),
      typeId: 'order',
    });
    expect(empty.config.cardTypes).toBeUndefined();
  });

  it('troca o tipo do card e volta ao padrão', () => {
    const board = boardWith();

    const typed = setCardType({
      lanes: board.lanes,
      cardId: 'x',
      typeId: 'order',
    });
    expect(typed[0]?.cards[0]?.typeId).toBe('order');
    const same = setCardType({ lanes: typed, cardId: 'x', typeId: 'order' });
    expect(same[0]?.cards[0]).toBe(typed[0]?.cards[0]);
    const back = setCardType({ lanes: typed, cardId: 'x', typeId: undefined });
    expect(back[0]?.cards[0]?.typeId).toBeUndefined();
  });

  it('registra a troca de tipo no histórico do card', () => {
    const before = boardWith();
    const after = {
      ...before,
      lanes: setCardType({ lanes: before.lanes, cardId: 'x', typeId: 'asset' }),
    };
    const recorded = withActivity({
      before,
      after,
      at: '2026-11-28T10:00:00Z',
      merge: false,
    });
    const back = withActivity({
      before: recorded,
      after: {
        ...recorded,
        lanes: setCardType({
          lanes: recorded.lanes,
          cardId: 'x',
          typeId: undefined,
        }),
      },
      at: '2026-11-28T10:01:00Z',
      merge: false,
    });

    expect((cardOf(back, 0)?.activity ?? []).map(activityText)).toEqual([
      'Tipo alterado para Patrimônio.',
      'Tipo alterado para Cartão.',
    ]);
  });

  it('acha o card pelo nome do tipo na busca e pelo tipo no filtro', () => {
    const types = [order, asset];
    const typed = { id: 'x', title: 'Notebooks', typeId: 'order' };
    const plain = { id: 'y', title: 'Cadeiras' };
    const orphan = { id: 'w', title: 'Velho', typeId: 'gone' };
    const query = { query: 'pedido', labels: [], keyPrefix: 'QD', types };

    expect(cardMatchesQuery({ ...query, card: typed })).toBe(true);
    expect(cardMatchesQuery({ ...query, card: plain })).toBe(false);
    expect(
      cardMatchesQuery({
        query: 'pedido',
        labels: [],
        keyPrefix: 'QD',
        card: typed,
      }),
    ).toBe(false);

    const none = new Set<string>();
    const orders = new Set(['order']);
    const defaults = new Set([DEFAULT_TYPE_KEY]);
    expect(cardMatchesTypes({ card: plain, typeKeys: none, types })).toBe(true);
    expect(cardMatchesTypes({ card: typed, typeKeys: orders, types })).toBe(
      true,
    );
    expect(cardMatchesTypes({ card: plain, typeKeys: orders, types })).toBe(
      false,
    );
    expect(cardMatchesTypes({ card: plain, typeKeys: defaults, types })).toBe(
      true,
    );
    expect(cardMatchesTypes({ card: orphan, typeKeys: defaults, types })).toBe(
      true,
    );
    expect(cardMatchesTypes({ card: typed, typeKeys: defaults, types })).toBe(
      false,
    );
  });

  it('lê o tipo gravado no card e o catálogo, descartando o que vier fora do formato', () => {
    const config = toConfig({
      keyPrefix: 'CMP',
      cardTypes: [
        order,
        { ...order, name: 'Repetido' },
        { id: 'blank', name: '  ', color: 'info' },
        { id: 'bad', name: 'Cor errada', color: 'roxo' },
        asset,
      ],
    });
    const lanes = toLanes([
      {
        id: 'a',
        title: 'A',
        cards: [
          { id: 'x', title: 'X', typeId: 'order' },
          { id: 'y', title: 'Y', typeId: 7 },
        ],
      },
    ]);

    expect(config.cardTypes).toEqual([order, asset]);
    expect(
      toConfig({ keyPrefix: 'CMP', cardTypes: [] }).cardTypes,
    ).toBeUndefined();
    expect(lanes?.[0]?.cards.map((card) => card.typeId)).toEqual([
      'order',
      undefined,
    ]);
  });
});
