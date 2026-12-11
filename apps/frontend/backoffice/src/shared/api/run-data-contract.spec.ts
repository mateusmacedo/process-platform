import { toRunProcessData } from './run-data-contract';

describe('toRunProcessData', () => {
  it('lê o que cada etapa deixou, pelo endereço, na ordem em que veio', () => {
    const data = toRunProcessData({
      order: {
        values: { valor: 500, urgente: true, motivo: 'Reposição' },
        exit: null,
        note: 'Sem pressa',
        inputs: {},
      },
      'payment/check': {
        values: {},
        exit: 'Baixo',
        note: null,
        inputs: { valor: 500 },
      },
    });

    expect([...(data?.keys() ?? [])]).toEqual(['order', 'payment/check']);
    expect(data?.get('order')).toEqual({
      values: { valor: 500, urgente: true, motivo: 'Reposição' },
      exit: null,
      note: 'Sem pressa',
      inputs: {},
    });
    expect(data?.get('payment/check')).toMatchObject({
      exit: 'Baixo',
      inputs: { valor: 500 },
    });
  });

  it('deixa de fora a etapa e o valor fora do formato', () => {
    const data = toRunProcessData({
      order: { values: { lista: ['a'], valor: 1 }, exit: '', note: 3 },
      ' ': { values: {} },
      broken: 'texto',
    });

    expect([...(data?.keys() ?? [])]).toEqual(['order']);
    expect(data?.get('order')).toEqual({
      values: { valor: 1 },
      exit: null,
      note: null,
      inputs: {},
    });
  });

  it('é nulo sem o campo', () => {
    expect(toRunProcessData(undefined)).toBeNull();
    expect(toRunProcessData(null)).toBeNull();
  });
});
