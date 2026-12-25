import {
  addSubscription,
  bindingRows,
  changeBinding,
  changeSubscription,
  freeKeys,
  looseBindings,
  removeSubscription,
  withBindingPath,
  withoutBinding,
  withSubscriptionKey,
} from './correlation-subscription-edits';
import type { CorrelationSubscription, Declarations } from './declarations';
import { SUBSCRIBED_DECLARATIONS } from './declarations-test-kit';

const declarations = SUBSCRIBED_DECLARATIONS;
const [SUBSCRIPTION] = declarations.correlationSubscriptions;
const [BINDING] = SUBSCRIPTION.bindings;

const bindingOf = (correlationPropertyRef: string) => ({
  correlationPropertyRef,
  dataPath: `etapas.a.${correlationPropertyRef.slice(2)}`,
});

/** A chave do pedido com as duas propriedades. */
const COMPOSITE: Declarations = {
  ...declarations,
  correlationKeys: [
    {
      id: 'k-pedido',
      name: 'Pedido',
      correlationPropertyRefs: ['p-motivo', 'p-valor', 'p-motivo'],
    },
  ],
};

describe('assinaturas de correlação', () => {
  it('oferece só a chave que ainda não tem assinatura', () => {
    expect(freeKeys(declarations).map(({ id }) => id)).toEqual(['k-motivo']);
  });

  it('acrescenta no fim a assinatura da primeira chave livre, ainda sem vínculos', () => {
    const added = addSubscription({ declarations, id: 'a-2' });

    expect(added.correlationSubscriptions).toEqual([
      SUBSCRIPTION,
      { id: 'a-2', correlationKeyRef: 'k-motivo', bindings: [] },
    ]);
    expect(freeKeys(added)).toEqual([]);
  });

  it('não muda nada quando toda chave já tem assinatura', () => {
    const full = addSubscription({ declarations, id: 'a-2' });

    expect(addSubscription({ declarations: full, id: 'a-3' })).toBe(full);
  });

  it('muda e remove só a assinatura pedida', () => {
    const two = addSubscription({ declarations, id: 'a-2' });
    const documentation = [{ text: 'O pedido do ERP.' }];

    const changed = changeSubscription({
      declarations: two,
      id: 'a-2',
      change: (subscription) => ({ ...subscription, documentation }),
    });
    const removed = removeSubscription({ declarations: changed, id: 'a-2' });

    expect(changed.correlationSubscriptions[0]).toBe(SUBSCRIPTION);
    expect(changed.correlationSubscriptions[1].documentation).toEqual(
      documentation,
    );
    expect(removed.correlationSubscriptions).toEqual([SUBSCRIPTION]);
  });
});

describe('vínculos da assinatura', () => {
  it('traz uma linha por propriedade da chave, com ou sem vínculo', () => {
    expect(
      bindingRows({ subscription: SUBSCRIPTION, declarations: COMPOSITE }),
    ).toEqual([
      { propertyId: 'p-motivo', name: 'Motivo do pedido', binding: undefined },
      { propertyId: 'p-valor', name: 'Valor do pedido', binding: BINDING },
    ]);
  });

  it('separa o vínculo repetido e o de uma propriedade que não é da chave', () => {
    const subscription: CorrelationSubscription = {
      ...SUBSCRIPTION,
      bindings: [
        BINDING,
        bindingOf('p-valor'),
        bindingOf('p-motivo'),
        bindingOf('p-sumiu'),
      ],
    };

    expect(looseBindings({ subscription, declarations })).toEqual([
      {
        position: 1,
        name: 'Valor do pedido',
        dataPath: 'etapas.a.valor',
        repeated: true,
      },
      {
        position: 2,
        name: 'Motivo do pedido',
        dataPath: 'etapas.a.motivo',
        repeated: false,
      },
      {
        position: 3,
        name: 'p-sumiu',
        dataPath: 'etapas.a.sumiu',
        repeated: false,
      },
    ]);
    expect(withoutBinding({ subscription, position: 1 }).bindings).toEqual([
      BINDING,
      bindingOf('p-motivo'),
      bindingOf('p-sumiu'),
    ]);
  });

  it('todo vínculo da chave que não existe fica solto', () => {
    const subscription = { ...SUBSCRIPTION, correlationKeyRef: 'k-sumiu' };

    expect(bindingRows({ subscription, declarations })).toEqual([]);
    expect(looseBindings({ subscription, declarations })).toHaveLength(1);
  });

  it('escreve o vínculo que faltava e muda só o que já existe', () => {
    const written = withBindingPath({
      subscription: SUBSCRIPTION,
      propertyId: 'p-motivo',
      id: 'b-2',
      dataPath: 'etapas.a.motivo',
    });
    const rewritten = withBindingPath({
      subscription: written,
      propertyId: 'p-valor',
      id: 'b-3',
      dataPath: 'etapas.b.valor',
    });

    expect(written.bindings[1]).toEqual({
      id: 'b-2',
      ...bindingOf('p-motivo'),
    });
    expect(rewritten.bindings).toEqual([
      { ...BINDING, dataPath: 'etapas.b.valor' },
      written.bindings[1],
    ]);
  });

  it.each([
    ['urn:process-platform:expression:cel', true],
    ['urn:outra:linguagem', false],
  ])('ao reescrever, a linguagem %s continua: %s', (language, kept) => {
    const subscription = {
      ...SUBSCRIPTION,
      bindings: [{ ...BINDING, language }],
    };

    const [binding] = withBindingPath({
      subscription,
      propertyId: 'p-valor',
      id: 'b-2',
      dataPath: 'etapas.b.valor',
    }).bindings;

    expect('language' in binding).toBe(kept);
  });

  it('muda só o primeiro vínculo da propriedade', () => {
    const subscription = { ...SUBSCRIPTION, bindings: [BINDING, BINDING] };
    const documentation = [{ text: 'Do ERP.' }];

    const changed = changeBinding({
      subscription,
      propertyId: 'p-valor',
      change: (binding) => ({ ...binding, documentation }),
    });

    expect(changed.bindings).toEqual([{ ...BINDING, documentation }, BINDING]);
  });

  it('ao trocar a chave, fica o vínculo da propriedade que a nova também tem', () => {
    const other = { id: 'k-outra', correlationPropertyRefs: ['p-valor'] };
    const correlationKeys = [...declarations.correlationKeys, other];
    const params = {
      subscription: SUBSCRIPTION,
      declarations: { ...declarations, correlationKeys },
    };

    expect(
      withSubscriptionKey({ ...params, correlationKeyRef: 'k-outra' }),
    ).toEqual({ ...SUBSCRIPTION, correlationKeyRef: 'k-outra' });
    expect(
      withSubscriptionKey({ ...params, correlationKeyRef: 'k-motivo' }),
    ).toEqual({ ...SUBSCRIPTION, correlationKeyRef: 'k-motivo', bindings: [] });
  });
});
