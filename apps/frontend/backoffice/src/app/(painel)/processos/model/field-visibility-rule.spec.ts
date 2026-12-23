import {
  comparisonOf,
  comparisonsFor,
  readFieldRule,
  ruleFor,
  writeFieldRule,
} from './field-visibility-rule';

describe('regra de exibição simples', () => {
  it.each([
    'formulario.tipo == "PJ"',
    'formulario.valor > 1000',
    'formulario.prazo <= "2026-12-20"',
    'formulario.aceite == false',
    'has(formulario.itens)',
    '!has(formulario.itens)',
  ])('lê e escreve de volta %s', (expression) => {
    const rule = readFieldRule(expression);
    expect(rule && writeFieldRule(rule)).toBe(expression);
  });

  it.each([
    '',
    'etapas.a.b == 1',
    'formulario.a == 1 && formulario.b == 2',
    'size(formulario.itens) > 1',
    '!formulario.aceite',
    'formulario.tipo ==',
  ])('não lê como simples: %s', (expression) => {
    expect(readFieldRule(expression)).toBeUndefined();
  });

  it('oferece as comparações de cada tipo', () => {
    const values = (type: Parameters<typeof comparisonsFor>[0]) =>
      comparisonsFor(type).map((option) => option.value);
    expect(values('checkbox')).toEqual(['checked', 'unchecked']);
    expect(values('list')).toEqual(['filled', 'empty']);
    expect(values('long-text')).toEqual(['filled', 'empty']);
    expect(values('choice')).toEqual(['==', '!=']);
    expect(values('number')).toEqual(['==', '!=', '>', '>=', '<', '<=']);
  });

  it.each([
    ['checkbox', 'checked', ''],
    ['checkbox', 'unchecked', ''],
    ['list', 'filled', ''],
    ['list', 'empty', ''],
    ['number', '>', '10'],
    ['text', '==', 'PJ'],
  ] as const)('monta e reconhece %s %s', (type, comparison, text) => {
    const rule = ruleFor({ name: 'x', type, comparison, text });
    expect(rule && comparisonOf({ rule, type })).toBe(comparison);
  });

  it('espera o valor antes de montar a regra', () => {
    const params = { name: 'x', comparison: '==' } as const;
    expect(ruleFor({ ...params, type: 'text', text: ' ' })).toBeUndefined();
    expect(ruleFor({ ...params, type: 'number', text: 'a' })).toBeUndefined();
  });

  it.each([
    ['number', 'formulario.x == "3"'],
    ['text', 'formulario.x == 3'],
    ['text', 'formulario.x > "a"'],
    ['checkbox', 'formulario.x != true'],
    ['number', 'has(formulario.x)'],
    ['list', 'formulario.x == "a"'],
  ] as const)('não representa no menu de %s: %s', (type, expression) => {
    const rule = readFieldRule(expression);
    expect(rule && comparisonOf({ rule, type })).toBeUndefined();
  });
});

describe('regra sobre um grupo', () => {
  it('pergunta se há alguma linha', () => {
    expect(comparisonsFor('group').map(({ label }) => label)).toEqual([
      'tem alguma linha',
      'não tem nenhuma linha',
    ]);
  });

  it.each([
    ['filled', 'has(formulario.socios)'],
    ['empty', '!has(formulario.socios)'],
  ] as const)('escreve e relê %s', (comparison, expression) => {
    const rule = ruleFor({
      name: 'socios',
      type: 'group',
      comparison,
      text: '',
    });

    expect(rule && writeFieldRule(rule)).toBe(expression);
    expect(readFieldRule(expression)).toEqual(rule);
  });
});
