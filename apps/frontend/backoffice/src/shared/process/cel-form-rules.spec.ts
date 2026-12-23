import { celFormRules } from './cel-form-rules';
import type { RuleAnswer } from './form-visibility';

const answers: Record<string, RuleAnswer> = {
  valor: 2,
  texto: 'ab',
  itens: [1, 2],
};

function matches(rule: string): boolean {
  return celFormRules.matches({ rule, answers });
}

describe('celFormRules', () => {
  it.each([
    'formulario.valor * 2 == 4',
    'size(formulario.itens) + 1 == 3',
    'formulario.itens.size() * 2 == 4',
    'size(formulario.texto) - 1 == 1',
    'formulario.texto.size() + 1 == 3',
    'size({"a": 1}) + 1 == 2',
    'size(b"ab") + 1 == 3',
    'b"ab".size() + 1 == 3',
    '{"a": 1}.size() + 1 == 2',
    'formulario.itens.all(item, item > 0)',
    'formulario.itens.exists_one(item, item == 1)',
    'formulario.valor in [1, 2u]',
  ])('calcula "%s" com todo número como decimal', (rule) => {
    expect(matches(rule)).toBe(true);
  });

  it.each([
    'string(formulario.valor) == "2"',
    'double("2") == formulario.valor',
    'formulario.itens[0] == 1',
    '{"a": 2}["a"] == formulario.valor',
    'formulario.itens.exists(item, int(item) == 1)',
    'google.protobuf.Duration{} == google.protobuf.Duration{}',
  ])('recusa "%s", que o backend não aceita', (rule) => {
    expect(matches(rule)).toBe(false);
    expect(matches(`${rule} || true`)).toBe(false);
  });

  it('dá o mesmo resultado na regra repetida, certa ou mal escrita', () => {
    expect([matches('1 =='), matches('1 ==')]).toEqual([false, false]);
    expect([matches('1 == 1'), matches('1 == 1')]).toEqual([true, true]);
  });

  it('continua calculando depois de encher o cache', () => {
    for (let index = 0; index <= 300; index++) {
      matches(`${index} == ${index}`);
    }

    expect(matches('formulario.valor == 2')).toBe(true);
  });
});

describe('celFormRules: os tetos da regra', () => {
  const NESTED =
    'formulario.l.all(a, formulario.l.all(b, formulario.l.all(c, c > 0)))';

  function evaluate(rule: string, size: number): boolean {
    const l = Array.from({ length: size }, () => 1);
    return celFormRules.matches({ rule, answers: { l } });
  }

  it.each([NESTED, `${NESTED} || true`, `${NESTED} && true`])(
    'oculta rápido o que passa de 10.000 voltas: "%s"',
    (rule) => {
      expect(evaluate(rule, 300)).toBe(false);
    },
  );

  it('calcula a regra aninhada que fica abaixo do teto', () => {
    expect(evaluate(NESTED, 20)).toBe(true);
  });

  it('para exatamente depois da volta de número 10.000', () => {
    const rule = 'formulario.l.all(i, i == 1)';

    expect([evaluate(rule, 10_000), evaluate(rule, 10_001)]).toEqual([
      true,
      false,
    ]);
  });

  it('recomeça a contagem a cada avaliação', () => {
    const rule = 'formulario.l.all(i, i == 1)';

    expect([evaluate(rule, 6_000), evaluate(rule, 6_000)]).toEqual([
      true,
      true,
    ]);
  });

  it('não interpreta a regra com mais de 500 caracteres', () => {
    const longest = `true${' '.repeat(496)}`;

    expect([evaluate(longest, 0), evaluate(`${longest} `, 0)]).toEqual([
      true,
      false,
    ]);
  });
});
