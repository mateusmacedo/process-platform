import type { UnknownRecord } from '@/shared/process/stored-values';

import { type FactNames, factText } from './fact-text';
import { FACT_CASES } from './fact-text-cases';

const LANES: Readonly<Record<string, string>> = {
  todo: 'A fazer',
  done: 'Concluído',
};

const NAMES: FactNames = {
  lane: (columnId) => LANES[columnId],
  cardType: (typeId) => (typeId === 't-order' ? 'Pedido' : undefined),
  person: (personId) => (personId === 'p-2' ? 'Bia' : undefined),
  field: (name) => (name === 'nota_fiscal' ? 'Nota fiscal' : undefined),
};

interface TextOfParams {
  readonly type: string;
  readonly body?: UnknownRecord;
}

function textOf({ type, body = {} }: TextOfParams): string {
  return factText({ type, body, names: NAMES });
}

describe('factText', () => {
  it.each(FACT_CASES)('escreve o fato %s', (_caso, type, body, expected) => {
    expect(textOf({ type, body })).toBe(expected);
  });

  it.each([
    ['um fato que o painel não conhece', 'card.misterioso.v1'],
    ['um nome herdado do objeto', 'toString'],
    ['um tipo vazio', ''],
  ])('escreve a frase neutra para %s', (_caso, type) => {
    expect(textOf({ type })).toBe('Mudança registrada.');
  });
});
