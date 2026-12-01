import { configureBoard } from './board-settings';
import { createBoard } from './board-state';
import { toLanes } from './stored-items';

const board = createBoard({
  lanes: [
    { id: 'todo', title: 'A fazer', cards: [] },
    {
      id: 'doing',
      title: 'Em andamento',
      wipLimit: 3,
      wipStrict: true,
      cards: [],
    },
    { id: 'done', title: 'Concluído', cards: [] },
  ],
});

describe('configureBoard e as colunas com limite', () => {
  it('liga o limite nas colunas marcadas e tira das desmarcadas', () => {
    const next = configureBoard({ board, limitLaneIds: ['todo'] });

    expect(next.lanes.map((lane) => [lane.wipEnabled, lane.wipLimit])).toEqual([
      [true, undefined],
      [undefined, undefined],
      [undefined, undefined],
    ]);
  });

  it('tira o limite da coluna que vira a de conclusão, mesmo sem a lista de colunas', () => {
    const next = configureBoard({ board, doneLaneId: 'doing' });

    expect(next.config.doneLaneId).toBe('doing');
    expect(next.lanes[1]?.wipLimit).toBeUndefined();
    expect(next.lanes[1]?.wipStrict).toBeUndefined();
  });

  it('não mexe nas colunas quando a configuração não fala delas', () => {
    expect(configureBoard({ board, keyPrefix: 'QD' })).toBe(board);
    expect(configureBoard({ board, limitLaneIds: ['doing'] }).lanes).toBe(
      board.lanes,
    );
  });

  it('lê o recurso de limite gravado na coluna', () => {
    const lanes = toLanes([
      { id: 'a', title: 'A', cards: [], wipEnabled: true },
      { id: 'b', title: 'B', cards: [], wipEnabled: 'sim' },
    ]);

    expect(lanes?.map((lane) => lane.wipEnabled)).toEqual([true, undefined]);
  });
});
