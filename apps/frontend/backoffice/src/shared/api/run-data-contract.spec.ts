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

  it('lê a lista de valores de textos e números', () => {
    const data = toRunProcessData({
      order: { values: { itens: ['a', 2], datas: ['2026-12-01'] } },
    });

    expect(data?.get('order')?.values).toEqual({
      itens: ['a', 2],
      datas: ['2026-12-01'],
    });
  });

  it('lê o resultado do "para cada": a lista com marcas e com o item sem valor', () => {
    const data = toRunProcessData({
      check: { values: { peso: [10, null, 7], ok: [true, false, null] } },
    });

    expect(data?.get('check')?.values).toEqual({
      peso: [10, null, 7],
      ok: [true, false, null],
    });
  });

  it('deixa de fora a etapa e o valor fora do formato', () => {
    const data = toRunProcessData({
      order: {
        values: { lista: [['a']], objetos: [{}], objeto: {}, valor: 1 },
        exit: '',
        note: 3,
      },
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

  it('lê as chaves dos campos sem conferência e não traz a lista vazia nem fora do formato', () => {
    const step = { values: { cnpj: '111' } };
    const data = toRunProcessData({
      a: { ...step, uncheckedFields: ['cnpj', '', 3] },
      b: { ...step, uncheckedFields: [] },
      c: { ...step, uncheckedFields: 'cnpj' },
    });

    expect(data?.get('a')?.uncheckedFields).toEqual(['cnpj']);
    expect(data?.get('b')).not.toHaveProperty('uncheckedFields');
    expect(data?.get('c')).not.toHaveProperty('uncheckedFields');
  });

  it('é nulo sem o campo', () => {
    expect(toRunProcessData(undefined)).toBeNull();
    expect(toRunProcessData(null)).toBeNull();
  });
});

describe('toRunProcessData: grupo e carga estruturada', () => {
  it('lê o objeto e a lista de objetos, com o que há dentro deles', () => {
    const values = {
      'origem.cliente': {
        nome: 'Ana',
        vip: true,
        apelido: null,
        endereco: { cidade: 'Recife' },
      },
      'origem.itens': [{ produto: 'Caixa', etiquetas: ['a', 'b'] }],
    };

    const data = toRunProcessData({ order: { values } });

    expect(data?.get('order')?.values).toEqual(values);
  });

  it('lê as linhas e deixa de fora a lista que mistura linhas e itens', () => {
    const data = toRunProcessData({
      a: {
        values: {
          socios: [{ nome: 'Ana', cota: 60, assina: false }],
          misto: [{ nome: 'Ana' }, 'x'],
          mistura: { socios: [{ nome: 'Ana' }, 'x'] },
          vazio: [{ nome: {} }],
        },
      },
    });

    expect(data?.get('a')?.values).toEqual({
      socios: [{ nome: 'Ana', cota: 60, assina: false }],
    });
  });
});

describe('toRunProcessData: arquivo', () => {
  const file = {
    fileId: 'f-1',
    taskId: 'r.t',
    name: 'a.pdf',
    mediaType: 'application/pdf',
    size: 1,
  };

  it('mantém a referência e a lista do "para cada"', () => {
    const data = toRunProcessData({
      s1: { values: { a: file, b: [file, null], c: [file, 'x', {}] } },
    });

    expect(data?.get('s1')?.values).toEqual({ a: file, b: [file, null] });
  });
});
