import { toRun } from './run-contract-readers';
import { toCorrelationKey } from './run-correlation-contract';

const FILLED = { key: 'k-pedido', values: { 'p-numero': 7 }, missing: [] };
const WITHOUT_VALUE = {
  key: 'k-loja',
  values: {},
  missing: ['Código da loja'],
};

const RUN_BODY = {
  runId: 'run-1',
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-1',
  processVersion: 2,
  trigger: 'manual',
  lifecycle: 'active',
};

describe('toCorrelationKey', () => {
  it('lê a chave preenchida e a que ficou sem valor', () => {
    expect(toCorrelationKey(FILLED)).toEqual(FILLED);
    expect(toCorrelationKey(WITHOUT_VALUE)).toEqual(WITHOUT_VALUE);
  });

  it('lê como vazio o que não veio', () => {
    expect(toCorrelationKey({ key: 'k-1' })).toEqual({
      key: 'k-1',
      values: {},
      missing: [],
    });
  });

  it.each([
    ['que não é um objeto', 'k-1'],
    ['sem o id', { ...FILLED, key: '' }],
    ['com a propriedade sem nome', { ...FILLED, missing: [''] }],
    ['com as propriedades fora de uma lista', { ...FILLED, missing: 'x' }],
  ])('recusa a chave %s', (_case, value) => {
    expect(toCorrelationKey(value)).toBeNull();
  });
});

describe('toRun: chaves de correlação', () => {
  it('lê as chaves da execução', () => {
    const correlationKeys = [FILLED, WITHOUT_VALUE];

    expect(toRun({ ...RUN_BODY, correlationKeys })?.correlationKeys).toEqual(
      correlationKeys,
    );
  });

  it('sem o campo, a execução não tem chave nenhuma', () => {
    expect(toRun(RUN_BODY)?.correlationKeys).toEqual([]);
  });

  it('recusa a execução com uma chave fora do contrato', () => {
    expect(toRun({ ...RUN_BODY, correlationKeys: [{}] })).toBeNull();
  });
});
