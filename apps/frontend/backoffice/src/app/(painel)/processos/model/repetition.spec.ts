import {
  NEW_REPETITION,
  type StepRepetition,
  withCompletionCondition,
  withConcurrency,
  withMode,
  withSourceExpression,
  withSourceKind,
} from './repetition';

const FULL: StepRepetition = {
  mode: 'parallel',
  maxConcurrency: 3,
  source: { kind: 'list', expression: 'etapas.pedido.itens' },
  completionCondition: 'repeticao.concluidas >= 1.0',
};

describe('edição da repetição de uma etapa', () => {
  it('começa com todas ao mesmo tempo, por uma lista ainda por escolher', () => {
    expect(NEW_REPETITION).toEqual({
      mode: 'parallel',
      source: { kind: 'list' },
    });
  });

  it('tira a expressão ao trocar a origem e mantém o resto', () => {
    expect(withSourceKind(FULL, 'candidates')).toEqual({
      ...FULL,
      source: { kind: 'candidates' },
    });
  });

  it('grava a expressão da origem e tira a que ficou em branco', () => {
    expect(withSourceExpression(NEW_REPETITION, 'etapas.a.b').source).toEqual({
      kind: 'list',
      expression: 'etapas.a.b',
    });
    expect(withSourceExpression(FULL, '  ').source).toStrictEqual({
      kind: 'list',
    });
  });

  it('tira o teto ao abrir uma de cada vez e o mantém ao mesmo tempo', () => {
    expect(withMode(FULL, 'sequential')).toStrictEqual({
      mode: 'sequential',
      source: FULL.source,
      completionCondition: FULL.completionCondition,
    });
    expect(withMode(FULL, 'parallel')).toEqual(FULL);
  });

  it('grava e tira o teto e a condição de conclusão', () => {
    expect(withConcurrency(NEW_REPETITION, 2).maxConcurrency).toBe(2);
    expect(withConcurrency(FULL, undefined)).not.toHaveProperty(
      'maxConcurrency',
    );
    expect(withCompletionCondition(NEW_REPETITION, 'true')).toEqual({
      ...NEW_REPETITION,
      completionCondition: 'true',
    });
    expect(withCompletionCondition(FULL, '')).not.toHaveProperty(
      'completionCondition',
    );
  });
});
