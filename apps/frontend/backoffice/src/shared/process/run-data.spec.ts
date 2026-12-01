import { parseRunData, parseValues, withStepData } from './run-data';

describe('parseValues', () => {
  it('mantém texto, número finito e caixa, e descarta o resto', () => {
    const values = parseValues({
      nome: 'Notebook',
      valor: 1500,
      urgente: false,
      vazio: null,
      lista: ['a'],
      infinito: Number.POSITIVE_INFINITY,
      grupo: { a: 1 },
    });

    expect(values).toEqual({ nome: 'Notebook', valor: 1500, urgente: false });
  });

  it('devolve nenhum valor para o que não é um grupo de valores', () => {
    expect(parseValues(undefined)).toEqual({});
    expect(parseValues('texto')).toEqual({});
    expect(parseValues(['a'])).toEqual({});
  });
});

describe('parseRunData', () => {
  it('lê os dados de cada etapa, com a saída, a observação e as entradas', () => {
    const data = parseRunData({
      pedido: { values: { valor: 1500 } },
      analise: { values: {}, exit: 'Rejeitado', note: 'Falta o orçamento' },
      'sub/avaliar': { values: { nota: 8 } },
      sub: { values: { passou: true }, inputs: { minimo: 7 } },
    });

    expect(data).toEqual({
      pedido: { values: { valor: 1500 } },
      analise: { values: {}, exit: 'Rejeitado', note: 'Falta o orçamento' },
      'sub/avaliar': { values: { nota: 8 } },
      sub: { values: { passou: true }, inputs: { minimo: 7 } },
    });
  });

  it('descarta a etapa ilegível e as entradas vazias, sem derrubar as outras', () => {
    const data = parseRunData({
      pedido: { values: { valor: 1500 }, inputs: {} },
      quebrada: 'texto',
    });

    expect(data).toEqual({ pedido: { values: { valor: 1500 } } });
    expect(data?.pedido?.inputs).toBeUndefined();
  });

  it('devolve indefinido quando não há dado legível', () => {
    expect(parseRunData(undefined)).toBeUndefined();
    expect(parseRunData({})).toBeUndefined();
    expect(parseRunData({ quebrada: 3 })).toBeUndefined();
  });
});

describe('withStepData', () => {
  it('guarda o que a etapa deixou, no lugar do que ela tinha deixado, sem mudar o original', () => {
    const before = { pedido: { values: { valor: 1 } } };

    const after = withStepData({
      data: before,
      stepRef: 'pedido',
      stepData: { values: { valor: 2 } },
    });

    expect(after).toEqual({ pedido: { values: { valor: 2 } } });
    expect(before.pedido.values.valor).toBe(1);
  });
});
