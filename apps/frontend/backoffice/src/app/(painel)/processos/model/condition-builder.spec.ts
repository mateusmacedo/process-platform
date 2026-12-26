import {
  operatorsFor,
  readCondition,
  typedValue,
  writeCondition,
} from './condition-builder';

describe('writeCondition', () => {
  it('escreve o dado, a comparação e o valor na linguagem de expressão', () => {
    const numeric = writeCondition({
      stepKey: 'pedido',
      dataKey: 'valor',
      operator: '>',
      value: 1000,
    });
    const flag = writeCondition({
      stepKey: 'pedido',
      dataKey: 'urgente',
      operator: '==',
      value: true,
    });

    expect(numeric).toBe('etapas.pedido.valor > 1000');
    expect(flag).toBe('etapas.pedido.urgente == true');
  });

  it('põe o texto entre aspas, com as aspas de dentro escapadas', () => {
    const text = writeCondition({
      stepKey: 'pedido',
      dataKey: 'origem',
      operator: '!=',
      value: 'Loja "matriz"',
    });

    expect(text).toBe('etapas.pedido.origem != "Loja \\"matriz\\""');
  });
});

describe('readCondition', () => {
  it('lê de volta o que o construtor escreveu', () => {
    const conditions = [
      { stepKey: 'pedido', dataKey: 'valor', operator: '>=', value: 12.5 },
      { stepKey: 'pedido', dataKey: 'urgente', operator: '==', value: false },
      {
        stepKey: 'a_1',
        dataKey: 'origem',
        operator: '!=',
        value: 'Loja "matriz"',
      },
      {
        stepKey: 'pedido',
        dataKey: 'prazo',
        operator: '<',
        value: '2026-12-31',
      },
      {
        stepKey: 'recebido',
        dataKey: 'cliente.endereco.CEP',
        operator: '==',
        value: '01000-000',
      },
    ] as const;

    for (const condition of conditions) {
      expect(readCondition(writeCondition(condition))).toEqual(condition);
    }
  });

  it('aceita espaços a mais e a comparação sem espaço', () => {
    expect(readCondition('  etapas.pedido.valor>1000  ')).toEqual({
      stepKey: 'pedido',
      dataKey: 'valor',
      operator: '>',
      value: 1000,
    });
  });

  it('não lê a expressão que o construtor não monta', () => {
    const others = [
      '',
      'etapas.pedido.valor > 1000 && etapas.pedido.urgente',
      'etapas.pedido.valor > etapas.pedido.limite',
      'entrada.limite > 10',
      'etapas.pedido.valor * 2',
      'etapas.pedido.origem == "sem fechar',
      "etapas.pedido.origem == 'aspas simples'",
      'etapas.pedido.valor > [1]',
    ];

    for (const expression of others) {
      expect(readCondition(expression)).toBeUndefined();
    }
  });
});

describe('operatorsFor', () => {
  function symbols(type: Parameters<typeof operatorsFor>[0]): string {
    return operatorsFor(type)
      .map((option) => option.value)
      .join(' ');
  }

  it('oferece igualdade ao texto e à lista, e também ordem ao número, à data e ao calculado', () => {
    expect(symbols('text')).toBe('== !=');
    expect(symbols('choice')).toBe('== !=');
    expect(symbols('number')).toBe('== != > >= < <=');
    expect(symbols('date')).toBe('== != > >= < <=');
    expect(symbols('computed')).toBe('== != > >= < <=');
  });

  it('oferece só a igualdade à caixa de marcação', () => {
    expect(symbols('checkbox')).toBe('==');
  });
});

describe('typedValue', () => {
  it('converte o número e recusa o que ainda não é um', () => {
    expect(typedValue({ type: 'number', text: ' 1500 ' })).toBe(1500);
    expect(typedValue({ type: 'number', text: 'mil' })).toBeUndefined();
    expect(typedValue({ type: 'number', text: '' })).toBeUndefined();
  });

  it('lê a caixa como marcada ou desmarcada', () => {
    expect(typedValue({ type: 'checkbox', text: 'true' })).toBe(true);
    expect(typedValue({ type: 'checkbox', text: 'false' })).toBe(false);
  });

  it('mantém o texto sem espaços nas pontas e recusa o vazio', () => {
    expect(typedValue({ type: 'text', text: ' Loja ' })).toBe('Loja');
    expect(typedValue({ type: 'date', text: '2026-12-31' })).toBe('2026-12-31');
    expect(typedValue({ type: 'choice', text: '  ' })).toBeUndefined();
  });
});
