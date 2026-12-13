import {
  toBoardDetails,
  toBoardSummary,
  toCard,
  toCardType,
  toColumn,
  toLabel,
  toPage,
} from './board-contract-readers';

describe('toBoardSummary', () => {
  it('lê o quadro com o padrão no que falta e deixa de fora a etiqueta sem cor conhecida', () => {
    expect(
      toBoardSummary({
        id: 'b-1',
        rules: 'nenhuma',
        labels: [{ id: 'l-1', name: 'X', color: 'roxo' }],
      }),
    ).toEqual({
      id: 'b-1',
      name: '',
      codePrefix: '',
      rules: [],
      doneColumnId: null,
      labels: [],
      cardCount: 0,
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
    expect(toPage({ value: {}, read: toColumn })).toEqual({
      items: [],
      nextCursor: null,
    });
  });

  it.each([
    ['que não é objeto', []],
    ['com um item fora do contrato', { items: [{ name: 'sem id' }] }],
  ])('não lê a página %s', (_caso, body) => {
    expect(toPage({ value: body, read: toColumn })).toBeNull();
  });
});

describe('toCard: arquivamento', () => {
  it('lê o arquivamento do cartão arquivado', () => {
    expect(
      toCard({
        id: 'k-1',
        columnId: 'c-1',
        archived: { at: '2026-12-01T10:00:00Z', rootId: 'k-0' },
      })?.archived,
    ).toEqual({ at: '2026-12-01T10:00:00Z', rootId: 'k-0' });
  });

  it('lê o arquivamento sem o cartão que levou junto como raiz vazia', () => {
    expect(
      toCard({
        id: 'k-1',
        columnId: 'c-1',
        archived: { at: '2026-12-01T10:00:00Z' },
      })?.archived,
    ).toEqual({ at: '2026-12-01T10:00:00Z', rootId: '' });
  });

  it.each([
    ['nulo', null],
    ['sem a data', { rootId: 'k-0' }],
    ['que não é objeto', 'sim'],
    ['ausente', undefined],
  ])('lê o arquivamento %s como cartão fora do arquivo', (_caso, archived) => {
    expect(
      toCard({ id: 'k-1', columnId: 'c-1', archived })?.archived,
    ).toBeNull();
  });
});

describe('toCard: espera por vaga', () => {
  const WAIT = {
    columnId: 'c-2',
    milestone: 'Em análise',
    runId: 'r-1',
    since: '2026-12-12T10:00:00Z',
    deadline: '2026-12-13T10:00:00Z',
    state: 'expired',
  };

  it('lê a espera por vaga na coluna do marco', () => {
    expect(
      toCard({ id: 'k-1', columnId: 'c-1', capacityWait: WAIT })?.capacityWait,
    ).toEqual(WAIT);
  });

  it.each([
    ['ausente, no cartão de antes da espera', undefined],
    ['nula', null],
    ['sem o prazo', { ...WAIT, deadline: undefined }],
    ['com um estado que o painel não conhece', { ...WAIT, state: 'parked' }],
  ])('lê a espera %s como cartão sem espera', (_caso, capacityWait) => {
    const card = toCard({ id: 'k-1', columnId: 'c-1', capacityWait });

    expect(card).not.toBeNull();
    expect(card?.capacityWait).toBeNull();
  });
});

describe('toLabel', () => {
  it('lê a etiqueta com a cor do contrato', () => {
    expect(toLabel({ id: 'l-1', name: 'Urgente', color: 'danger' })).toEqual({
      id: 'l-1',
      name: 'Urgente',
      color: 'danger',
    });
  });

  it('lê o nome que falta como vazio', () => {
    expect(toLabel({ id: 'l-1', color: 'info' })).toEqual({
      id: 'l-1',
      name: '',
      color: 'info',
    });
  });

  it.each([
    ['sem id', { color: 'danger' }],
    ['com a cor desconhecida', { id: 'l-1', color: 'roxo' }],
    ['que não é objeto', 'l-1'],
  ])('não lê a etiqueta %s', (_caso, value) => {
    expect(toLabel(value)).toBeNull();
  });
});

describe('toCardType', () => {
  it('lê o tipo com os campos, a contagem e a revisão', () => {
    expect(
      toCardType({
        id: 't-1',
        name: 'Pedido',
        color: 'info',
        fields: { type: 'object' },
        cardCount: 3,
        revision: 2,
      }),
    ).toEqual({
      id: 't-1',
      name: 'Pedido',
      color: 'info',
      fields: { type: 'object' },
      cardCount: 3,
      revision: 2,
    });
  });

  it('não lê o tipo sem cor conhecida', () => {
    expect(toCardType({ id: 't-1', color: 'roxo' })).toBeNull();
    expect(toCardType(null)).toBeNull();
  });
});
