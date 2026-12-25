import type {
  CorrelationPropertyBinding,
  CorrelationSubscription,
  Declarations,
} from './declarations';
import {
  CORRELATION_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from './declarations-test-kit';
import {
  calculatedKeyIds,
  messageCriterion,
  reachesEveryWait,
} from './message-criterion';

const [SUBSCRIPTION] = SUBSCRIBED_DECLARATIONS.correlationSubscriptions;
const [BINDING] = SUBSCRIPTION.bindings;
const [KEY, OTHER_KEY] = SUBSCRIBED_DECLARATIONS.correlationKeys;

function withBinding(patch: Partial<CorrelationPropertyBinding>): Declarations {
  return withSubscriptions([
    { ...SUBSCRIPTION, bindings: [{ ...BINDING, ...patch }] },
  ]);
}

function withSubscriptions(
  correlationSubscriptions: readonly CorrelationSubscription[],
): Declarations {
  return { ...SUBSCRIBED_DECLARATIONS, correlationSubscriptions };
}

describe('messageCriterion', () => {
  it('é por predicado quando a mensagem leva ao menos uma chave calculada', () => {
    expect(
      messageCriterion({
        messageRef: 'm-pedido',
        declarations: SUBSCRIBED_DECLARATIONS,
      }),
    ).toEqual({
      criterion: 'predicate',
      learnedKeys: [OTHER_KEY],
      calculatedKeys: [KEY],
    });
  });

  it('é por chave quando nenhuma das chaves dela é calculada', () => {
    expect(
      messageCriterion({
        messageRef: 'm-pedido',
        declarations: CORRELATION_DECLARATIONS,
      }),
    ).toEqual({
      criterion: 'key',
      learnedKeys: [KEY],
      calculatedKeys: [],
    });
  });

  it('é pelo nome quando a mensagem não leva chave, mesmo com outra chave calculada', () => {
    expect(
      messageCriterion({
        messageRef: 'm-aviso',
        declarations: SUBSCRIBED_DECLARATIONS,
      }).criterion,
    ).toBe('name');
  });

  it.each([
    ['numa linguagem que não se calcula', { language: 'urn:outra' }],
    ['em branco', { messagePath: ' ' }],
  ])('não conta a chave com a expressão da mensagem %s', (_, patch) => {
    const [property, ...others] = SUBSCRIBED_DECLARATIONS.correlationProperties;
    const [expression] = property.retrievalExpressions;
    const retrievalExpressions = [{ ...expression, ...patch }];

    expect(
      messageCriterion({
        messageRef: 'm-pedido',
        declarations: {
          ...SUBSCRIBED_DECLARATIONS,
          correlationProperties: [
            { ...property, retrievalExpressions },
            ...others,
          ],
        },
      }),
    ).toEqual({
      criterion: 'key',
      learnedKeys: [OTHER_KEY],
      calculatedKeys: [],
    });
  });

  it('não conta a chave com uma propriedade que a mensagem não traz', () => {
    const key = { ...KEY, correlationPropertyRefs: ['p-valor', 'p-sumiu'] };

    expect(
      messageCriterion({
        messageRef: 'm-pedido',
        declarations: { ...SUBSCRIBED_DECLARATIONS, correlationKeys: [key] },
      }).criterion,
    ).toBe('name');
  });
});

describe('calculatedKeyIds', () => {
  it('traz a chave com um vínculo escrito para cada propriedade', () => {
    expect([...calculatedKeyIds(SUBSCRIBED_DECLARATIONS)]).toEqual([
      'k-pedido',
    ]);
  });

  it.each([
    ['sem vínculo', withSubscriptions([{ ...SUBSCRIPTION, bindings: [] }])],
    ['com o vínculo em branco', withBinding({ dataPath: '' })],
    ['noutra linguagem', withBinding({ language: 'urn:outra' })],
    [
      'de uma chave que não existe',
      withSubscriptions([{ ...SUBSCRIPTION, correlationKeyRef: 'k-sumiu' }]),
    ],
    [
      'de uma chave sem propriedade',
      {
        ...SUBSCRIBED_DECLARATIONS,
        correlationKeys: [{ ...KEY, correlationPropertyRefs: [] }],
      },
    ],
  ])('deixa de fora a assinatura %s', (_, declarations) => {
    expect(calculatedKeyIds(declarations).size).toBe(0);
  });

  it('da propriedade repetida, vale o primeiro vínculo', () => {
    const blank = { ...BINDING, dataPath: '' };

    expect(
      calculatedKeyIds(
        withSubscriptions([{ ...SUBSCRIPTION, bindings: [blank, BINDING] }]),
      ).size,
    ).toBe(0);
  });
});

describe('reachesEveryWait', () => {
  const reach = (messageName: string, filled: readonly string[]) =>
    reachesEveryWait({
      messageName,
      declarations: SUBSCRIBED_DECLARATIONS,
      hasValue: (keyId) => filled.includes(keyId),
    });

  it('vale quando uma chave calculada da mensagem tem valor', () => {
    expect(reach('pedido.recebido', ['k-pedido'])).toBe(true);
  });

  it('não vale sem o valor, com valor só na chave da conversa nem para a mensagem desconhecida', () => {
    expect(reach('pedido.recebido', [])).toBe(false);
    expect(reach('pedido.recebido', ['k-motivo'])).toBe(false);
    expect(reach('aviso', ['k-pedido'])).toBe(false);
    expect(reach('sumiu', ['k-pedido'])).toBe(false);
  });
});
