import { toOccurrences, toTrigger } from './binding-trigger-contract';

const COLUMN = {
  kind: 'column',
  event: 'card.enteredColumn',
  origin: 'human',
  columnId: 'c-todo',
  cardTypeMatch: 'any',
  cardTypeId: null,
};

const EVENT = {
  kind: 'event',
  event: 'process.startOccurred',
  origin: 'system',
  columnId: 'c-pedidos',
  cardTypeMatch: 'default',
  cardTypeId: null,
  starts: [
    { nodeId: 'todo-mes', name: 'Todo mês', kind: 'timer' },
    {
      nodeId: 'pedido',
      name: 'Pedido recebido',
      kind: 'message',
      eventName: 'pedido-recebido',
    },
  ],
};

describe('gatilho do vínculo', () => {
  it('lê o por evento com os Inícios da versão', () => {
    expect(toTrigger(EVENT)).toEqual({
      kind: 'event',
      columnId: 'c-pedidos',
      cardTypeMatch: 'default',
      cardTypeId: null,
      starts: EVENT.starts,
    });
  });

  it('lê o por coluna com o Início escolhido, e o antigo, que não diz o tipo, como por coluna', () => {
    expect(toTrigger({ ...COLUMN, startNodeId: 'balcao' })).toMatchObject({
      kind: 'column',
      startNodeId: 'balcao',
    });
    const { kind: _kind, ...old } = COLUMN;
    expect(toTrigger(old)).toEqual({
      kind: 'column',
      columnId: 'c-todo',
      cardTypeMatch: 'any',
      cardTypeId: null,
    });
  });

  it('deixa de fora o Início que não reconhece e usa o endereço no que não tem nome', () => {
    const starts = [
      { nodeId: 'a', kind: 'conditional' },
      { nodeId: 'b', kind: 'signal' },
      'texto',
    ];

    expect(toTrigger({ ...EVENT, starts })?.starts).toEqual([
      { nodeId: 'b', name: 'b', kind: 'signal' },
    ]);
    expect(toTrigger({ ...EVENT, starts: undefined })?.starts).toEqual([]);
  });

  it.each([
    ['sem coluna', { ...COLUMN, columnId: '' }],
    ['de um tipo desconhecido', { ...COLUMN, kind: 'schedule' }],
    ['com um filtro desconhecido', { ...COLUMN, cardTypeMatch: 'x' }],
    ['que não é um objeto', 'column'],
  ])('recusa o gatilho %s', (_caso, value) => {
    expect(toTrigger(value)).toBeNull();
  });
});

describe('eventos que não viraram cartão', () => {
  it('lê os que esperam e os recusados por motivo', () => {
    const refused = [
      {
        code: 'binding_version_replaced',
        count: 2,
        lastAt: '2026-12-26T14:05:32Z',
      },
    ];

    expect(toOccurrences({ waiting: 3, refused })).toEqual({
      waiting: 3,
      refused,
    });
    expect(
      toOccurrences({ refused: [{ code: 'column_locked', count: 1 }] }),
    ).toEqual({
      waiting: 0,
      refused: [{ code: 'column_locked', count: 1, lastAt: '' }],
    });
  });

  it('não diz nada quando todos viraram cartão ou a resposta não os traz', () => {
    expect(toOccurrences(undefined)).toBeUndefined();
    expect(toOccurrences({ waiting: 0, refused: [] })).toBeUndefined();
    expect(toOccurrences({ refused: [{ count: 1 }] })).toBeUndefined();
  });
});
