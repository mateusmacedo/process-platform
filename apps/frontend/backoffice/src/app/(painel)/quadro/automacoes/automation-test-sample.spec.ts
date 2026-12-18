import {
  NO_SAMPLE_EXTRAS,
  sampleCardExtras,
  sampleEventExtras,
} from './automation-test-sample';

describe('sampleCardExtras', () => {
  it('não manda nenhum campo do cartão quando nada foi preenchido', () => {
    expect(sampleCardExtras(NO_SAMPLE_EXTRAS)).toEqual({});
  });

  it('manda o título sem as bordas e as contagens como número', () => {
    expect(
      sampleCardExtras({
        ...NO_SAMPLE_EXTRAS,
        title: '  Pedido  ',
        siblingsTotal: '3',
        siblingsDone: '1',
      }),
    ).toEqual({ title: 'Pedido', siblingsTotal: 3, siblingsDone: 1 });
  });

  it('deixa de fora o título só com espaços e a contagem que não é número', () => {
    expect(
      sampleCardExtras({
        ...NO_SAMPLE_EXTRAS,
        title: '   ',
        siblingsTotal: 'abc',
        siblingsDone: '   ',
      }),
    ).toEqual({});
  });
});

describe('sampleEventExtras', () => {
  it('não manda instante nem causa quando estão vazios', () => {
    expect(sampleEventExtras(NO_SAMPLE_EXTRAS)).toEqual({});
  });

  it('manda o instante e a causa preenchidos, sem as bordas', () => {
    expect(
      sampleEventExtras({
        ...NO_SAMPLE_EXTRAS,
        instant: ' 2026-12-17T12:00:00Z ',
        cause: 'completed',
      }),
    ).toEqual({ instant: '2026-12-17T12:00:00Z', cause: 'completed' });
  });
});
