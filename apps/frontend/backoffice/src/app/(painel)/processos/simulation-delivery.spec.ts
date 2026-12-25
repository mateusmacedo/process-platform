import type { SimulationCorrelation } from '@/shared/api/process-simulation-contract';

import {
  CORRELATION_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from './model/declarations-test-kit';
import {
  type AwaitedMessage,
  messageRecipients,
  type RecipientsParams,
  recipientText,
} from './simulation-delivery';
import { openStep, resultOf } from './simulation-test-kit';

const ORDER: AwaitedMessage = {
  exception: null,
  messageName: 'pedido.recebido',
};
const FILLED: SimulationCorrelation = {
  key: 'k-pedido',
  step: null,
  values: { 'p-valor': 1 },
  failed: [],
};

function reached(
  patch: Partial<Omit<RecipientsParams, 'result'>> = {},
  correlations: readonly SimulationCorrelation[] = [FILLED],
) {
  const open = [
    openStep({ token: 't1' }),
    openStep({ token: 't2' }),
    openStep({ token: 't3' }),
  ];
  const awaited = new Map([
    ['t1', [ORDER]],
    ['t2', [{ exception: 'borda', messageName: 'aviso' }]],
    ['t3', [{ ...ORDER, exception: 'borda' }]],
  ]);
  return messageRecipients({
    messageName: ORDER.messageName,
    result: resultOf({ open, correlations }),
    awaited,
    declarations: SUBSCRIBED_DECLARATIONS,
    ...patch,
  }).map(({ token }) => token);
}

describe('messageRecipients', () => {
  it('traz todas as etapas que esperam a mensagem, por elas mesmas ou por uma borda', () => {
    expect(reached()).toEqual(['t1', 't3']);
  });

  it('não traz ninguém quando as chaves da mensagem não saem dos dados', () => {
    expect(reached({ declarations: CORRELATION_DECLARATIONS })).toEqual([]);
  });

  it.each([
    ['ainda não tem valor', { ...FILLED, failed: ['Valor do pedido'] }],
    ['é de um processo chamado', { ...FILLED, step: 'sub' }],
    ['é outra', { ...FILLED, key: 'k-motivo' }],
  ])('não traz ninguém quando a chave preenchida %s', (_, correlation) => {
    expect(reached({}, [correlation])).toEqual([]);
  });

  it('não traz ninguém para a mensagem que não está nas definições', () => {
    expect(reached({ messageName: 'outra' })).toEqual([]);
  });
});

describe('recipientText', () => {
  it('diz a etapa e, na coleção, o item dela', () => {
    expect(recipientText(openStep())).toBe('Etapa A');
    expect(
      recipientText(openStep({ item: { index: 0, value: 'Caixa' } })),
    ).toBe('Etapa A, Item 1: Caixa');
  });
});
