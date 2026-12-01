import { planOf, step, subprocess } from './engine-test-kit';
import {
  type Evaluation,
  type ExpressionEngine,
  evaluateRule,
  evaluateValue,
  expressionScope,
} from './expression';
import type { RunData } from './run-data';

/** Linguagem de teste: devolve sempre o resultado dado, para conferir só o que a porta faz com ele. */
function answering(evaluation: Evaluation): ExpressionEngine {
  return {
    evaluate: () => evaluation,
    check: () => ({ ok: true, references: [] }),
  };
}

const scope = { etapas: {}, entrada: {} };

describe('expressionScope', () => {
  const plan = planOf([
    step({ id: 'b1', to: 'b2', data: { key: 'pedido' } }),
    step({ id: 'b2', to: 'sub' }),
    subprocess({
      id: 'sub',
      inner: [step({ id: 'i1', data: { key: 'avaliar' } })],
      data: { key: 'analise' },
    }),
  ]);
  const data: RunData = {
    b1: { values: { valor: 1500 } },
    b2: { values: { saida: 'campo antigo' }, exit: 'Aprovado', note: 'ok' },
    sub: { values: { passou: true }, inputs: { minimo: 7 } },
    'sub/i1': { values: { nota: 8 } },
  };

  it('na raiz, oferece as etapas do nível pela chave, com a saída e o parecer, e nenhuma entrada', () => {
    const rootScope = expressionScope({ level: plan, data });

    expect(rootScope).toEqual({
      etapas: {
        pedido: { valor: 1500 },
        b2: { saida: 'Aprovado', parecer: 'ok' },
        analise: { passou: true },
      },
      entrada: {},
    });
  });

  it('dentro do subprocesso, oferece só as etapas de dentro e as entradas dele', () => {
    const inner = plan.steps[2]?.inner;
    if (inner === undefined) {
      throw new Error('O subprocesso de teste não tem processo interno.');
    }

    const innerScope = expressionScope({ level: inner, scope: 'sub', data });

    expect(innerScope).toEqual({
      etapas: { avaliar: { nota: 8 } },
      entrada: { minimo: 7 },
    });
  });

  it('deixa de fora a etapa que ainda não produziu dado', () => {
    const emptyScope = expressionScope({ level: plan, data: {} });

    expect(emptyScope).toEqual({ etapas: {}, entrada: {} });
  });
});

describe('evaluateRule', () => {
  it('devolve se a condição foi atendida', () => {
    const met = evaluateRule({
      expressions: answering({ ok: true, value: true }),
      expression: 'x',
      scope,
    });

    expect(met).toEqual({ ok: true, met: true });
  });

  it('recusa o resultado que não é verdadeiro nem falso', () => {
    const result = evaluateRule({
      expressions: answering({ ok: true, value: 'sim' }),
      expression: 'x',
      scope,
    });

    expect(result).toEqual({
      ok: false,
      message: 'A condição precisa resultar em verdadeiro ou falso.',
    });
  });

  it('repassa o motivo quando a expressão não pôde ser calculada', () => {
    const failure: Evaluation = { ok: false, message: 'Falhou.' };

    const result = evaluateRule({
      expressions: answering(failure),
      expression: 'x',
      scope,
    });

    expect(result).toBe(failure);
  });
});

describe('evaluateValue', () => {
  it('aceita texto, número finito e verdadeiro ou falso', () => {
    for (const value of ['texto', 12.5, false]) {
      const result = evaluateValue({
        expressions: answering({ ok: true, value }),
        expression: 'x',
        scope,
      });

      expect(result).toEqual({ ok: true, value });
    }
  });

  it('recusa o que não é um dado simples', () => {
    for (const value of [null, ['a'], { a: 1 }, Number.NaN]) {
      const result = evaluateValue({
        expressions: answering({ ok: true, value }),
        expression: 'x',
        scope,
      });

      expect(result).toEqual({
        ok: false,
        message:
          'A expressão precisa resultar em texto, número ou verdadeiro/falso.',
      });
    }
  });

  it('repassa o motivo quando a expressão não pôde ser calculada', () => {
    const failure: Evaluation = { ok: false, message: 'Falhou.' };

    const result = evaluateValue({
      expressions: answering(failure),
      expression: 'x',
      scope,
    });

    expect(result).toBe(failure);
  });
});
