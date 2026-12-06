import {
  toBoardDetails,
  toBoardSummary,
  toCard,
  toColumn,
  toPage,
} from './board-contract';

describe('toBoardSummary', () => {
  it('lê o quadro com o padrão no que falta e deixa de fora a etiqueta sem cor conhecida', () => {
    expect(
      toBoardSummary({
        id: 'b-1',
        rules: 'nenhuma',
        labels: [{ id: 'l-1', name: 'X', color: 'roxo' }],
        legacyBindings: { startBindings: [] },
      }),
    ).toEqual({
      id: 'b-1',
      name: '',
      codePrefix: '',
      rules: [],
      doneColumnId: null,
      labels: [],
      cardCount: 0,
      legacyBindings: { startBindings: [] },
      revision: 0,
    });
  });

  it.each([
    ['sem id', { name: 'X' }],
    ['que não é objeto', 'quadro'],
  ])('não lê o quadro %s', (_caso, body) => {
    expect(toBoardSummary(body)).toBeNull();
  });
});

describe('toBoardDetails', () => {
  it('não lê o quadro com um tipo de cartão fora do contrato', () => {
    expect(
      toBoardDetails({ id: 'b-1', columns: [], cardTypes: [{ id: 't-1' }] }),
    ).toBeNull();
  });

  it('lê o quadro sem colunas nem tipos como listas vazias', () => {
    expect(toBoardDetails({ id: 'b-1' })).toMatchObject({
      columns: [],
      cardTypes: [],
    });
  });

  it('não lê detalhes de quem não é quadro', () => {
    expect(toBoardDetails(null)).toBeNull();
  });

  it('lê o tipo de cartão sem nome e sem campos', () => {
    expect(
      toBoardDetails({
        id: 'b-1',
        cardTypes: [{ id: 't-1', color: 'info', fields: 'x' }],
      })?.cardTypes,
    ).toEqual([
      {
        id: 't-1',
        name: '',
        color: 'info',
        fields: {},
        cardCount: 0,
        revision: 0,
      },
    ]);
  });
});

describe('toColumn', () => {
  it('lê a coluna sem limite quando o limite vem fora do formato', () => {
    expect(
      toColumn({ id: 'c-1', wip: { limit: -1, strict: true } })?.wip,
    ).toBeNull();
    expect(toColumn({ id: 'c-1', wip: { limit: 2 } })?.wip).toEqual({
      limit: 2,
      strict: false,
    });
  });

  it('não lê a coluna sem id', () => {
    expect(toColumn({ name: 'A' })).toBeNull();
  });
});

describe('toCard', () => {
  it('deixa de fora o checklist fora do contrato e lê filhos ausentes como zero', () => {
    const card = toCard({
      id: 'k-1',
      columnId: 'c-1',
      checklist: [{ text: 'sem id' }],
      children: 'muitos',
      labelIds: ['l-1', 3],
    });

    expect(card).toMatchObject({
      checklist: [],
      children: { total: 0, done: 0 },
      labelIds: [],
    });
  });

  it('lê o item do checklist sem texto', () => {
    expect(
      toCard({ id: 'k-1', columnId: 'c-1', checklist: [{ id: 'i-1' }] })
        ?.checklist,
    ).toEqual([{ id: 'i-1', text: '', done: false }]);
  });
});

describe('toPage', () => {
  it('lê a página sem itens e sem cursor', () => {
    expect(toPage({}, toColumn)).toEqual({ items: [], nextCursor: null });
  });

  it.each([
    ['que não é objeto', []],
    ['com um item fora do contrato', { items: [{ name: 'sem id' }] }],
  ])('não lê a página %s', (_caso, body) => {
    expect(toPage(body, toColumn)).toBeNull();
  });
});
