import {
  fakeMessageActivation,
  fakeMessageSubscription,
  fakeRun,
} from '@/shared/api/run-api-fake';
import type { RunData } from '@/shared/api/run-contract';

import {
  CORRELATION_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from '../model/declarations-test-kit';
import { messageWaitsWithReach } from './message-reach';

const messageName = 'pedido.recebido';
const FILLED = { key: 'k-pedido', values: { 'p-valor': 10 }, missing: [] };
const EMPTY = {
  key: 'k-pedido',
  values: {},
  missing: ['Valor do pedido'],
};

const COLLECT = fakeMessageSubscription({
  activationId: 'token-1',
  step: 'cobrar',
  stepName: 'Cobrar',
  messageName,
});
const ITEM = fakeMessageSubscription({
  activationId: 'token-2',
  step: 'separar',
  stepName: 'Separar',
  messageName,
});
const boundary = (name: string) =>
  fakeMessageSubscription({
    activationId: 'token-3',
    step: 'conferir',
    stepName: 'Conferir',
    messageName,
    exception: { id: 'x-1', name, interrupting: true },
  });
const NOTICE = fakeMessageSubscription({ messageName: 'aviso' });

function runWith(overrides: Partial<RunData>): RunData {
  return fakeRun({
    activations: [
      fakeMessageActivation({ activationId: 'token-1', step: 'cobrar' }),
      fakeMessageActivation({
        activationId: 'token-2',
        step: 'separar',
        item: { index: 1, value: 'Caixa' },
      }),
    ],
    messageSubscriptions: [COLLECT, ITEM, boundary('Pagou'), NOTICE],
    correlationKeys: [FILLED],
    ...overrides,
  });
}

describe('messageWaitsWithReach', () => {
  it('com a chave calculada pelos dados, diz as outras esperas da mesma mensagem', () => {
    const waits = messageWaitsWithReach({
      run: runWith({}),
      declarations: SUBSCRIBED_DECLARATIONS,
    });

    expect(waits.map(({ alsoReaches }) => alsoReaches)).toEqual([
      ['Separar, Item 2: Caixa', 'Conferir, pela borda "Pagou"'],
      ['Cobrar', 'Conferir, pela borda "Pagou"'],
      ['Cobrar', 'Separar, Item 2: Caixa'],
      undefined,
    ]);
  });

  it('diz a borda sem nome', () => {
    const [first] = messageWaitsWithReach({
      run: runWith({ messageSubscriptions: [COLLECT, boundary('')] }),
      declarations: SUBSCRIBED_DECLARATIONS,
    });

    expect(first.alsoReaches).toEqual(['Conferir, pela borda "sem nome"']);
  });

  it.each([
    ['sem o valor da chave', SUBSCRIBED_DECLARATIONS, EMPTY],
    ['sem assinatura da chave', CORRELATION_DECLARATIONS, FILLED],
  ])('%s, a mensagem é de uma espera só', (_, declarations, key) => {
    const run = runWith({ correlationKeys: [key] });

    for (const wait of messageWaitsWithReach({ run, declarations })) {
      expect(wait).not.toHaveProperty('alsoReaches');
    }
  });
});
