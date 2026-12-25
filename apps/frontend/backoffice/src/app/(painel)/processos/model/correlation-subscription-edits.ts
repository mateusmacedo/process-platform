/** Edição das assinaturas de correlação, as chaves que o processo calcula pelos dados dele, sempre devolvendo uma cópia. */

import { isCelLanguage, keyProperties, propertyName } from './correlation';
import type { NewCorrelationParams } from './correlation-edits';
import type { RemoveParams } from './declaration-edits';
import type {
  CorrelationKey,
  CorrelationPropertyBinding,
  CorrelationSubscription,
  Declarations,
} from './declarations';

/** As chaves que ainda não têm assinatura: cada chave tem uma só. */
export function freeKeys(
  declarations: Declarations,
): readonly CorrelationKey[] {
  const calculated = new Set(
    declarations.correlationSubscriptions.map(
      (subscription) => subscription.correlationKeyRef,
    ),
  );
  return declarations.correlationKeys.filter((key) => !calculated.has(key.id));
}

/** A assinatura da primeira chave livre, ainda sem dizer de onde vem cada propriedade; sem chave livre, nada muda. */
export function addSubscription({
  declarations,
  id,
}: NewCorrelationParams): Declarations {
  const [key] = freeKeys(declarations);
  if (key === undefined) {
    return declarations;
  }
  return {
    ...declarations,
    correlationSubscriptions: [
      ...declarations.correlationSubscriptions,
      { id, correlationKeyRef: key.id, bindings: [] },
    ],
  };
}

export interface ChangeSubscriptionParams extends NewCorrelationParams {
  readonly change: (
    subscription: CorrelationSubscription,
  ) => CorrelationSubscription;
}

export function changeSubscription({
  declarations,
  id,
  change,
}: ChangeSubscriptionParams): Declarations {
  return {
    ...declarations,
    correlationSubscriptions: declarations.correlationSubscriptions.map(
      (subscription) =>
        subscription.id === id ? change(subscription) : subscription,
    ),
  };
}

export function removeSubscription({
  declarations,
  id,
}: RemoveParams): Declarations {
  return {
    ...declarations,
    correlationSubscriptions: declarations.correlationSubscriptions.filter(
      (subscription) => subscription.id !== id,
    ),
  };
}

export interface SubscriptionParams {
  readonly subscription: CorrelationSubscription;
  readonly declarations: Declarations;
}

/** Uma propriedade da chave e o vínculo dela, que falta enquanto a pessoa não escreve a expressão. */
export interface BindingRow {
  readonly propertyId: string;
  readonly name: string;
  readonly binding: CorrelationPropertyBinding | undefined;
}

/** Uma linha por propriedade da chave, na ordem dela; da propriedade repetida, vale o primeiro vínculo, como na execução. */
export function bindingRows(params: SubscriptionParams): readonly BindingRow[] {
  const { subscription, declarations } = params;
  const id = subscription.correlationKeyRef;
  return keyProperties({ declarations, id }).map((propertyId) => ({
    propertyId,
    name: propertyName({ declarations, id: propertyId }),
    binding: subscription.bindings.find(
      (binding) => binding.correlationPropertyRef === propertyId,
    ),
  }));
}

/** Um vínculo que a execução não usa: o repetido ou o de uma propriedade que não é da chave. */
export interface LooseBinding {
  /** WHY: o documento aceita o vínculo sem id; só a posição o identifica. */
  readonly position: number;
  readonly name: string;
  readonly dataPath: string;
  readonly repeated: boolean;
}

export function looseBindings(
  params: SubscriptionParams,
): readonly LooseBinding[] {
  const { subscription, declarations } = params;
  const id = subscription.correlationKeyRef;
  const unread = new Set(keyProperties({ declarations, id }));
  const bound = new Set<string>();
  const loose: LooseBinding[] = [];
  subscription.bindings.forEach((binding, position) => {
    const { correlationPropertyRef: propertyId, dataPath } = binding;
    if (unread.delete(propertyId)) {
      bound.add(propertyId);
      return;
    }
    const name = propertyName({ declarations, id: propertyId });
    loose.push({ position, name, dataPath, repeated: bound.has(propertyId) });
  });
  return loose;
}

export interface ChooseKeyParams extends SubscriptionParams {
  readonly correlationKeyRef: string;
}

/** A assinatura de outra chave; o vínculo de uma propriedade que a chave nova não tem sai. */
export function withSubscriptionKey({
  subscription,
  declarations,
  correlationKeyRef,
}: ChooseKeyParams): CorrelationSubscription {
  const chosen = { ...subscription, correlationKeyRef };
  const kept = new Set(keyProperties({ declarations, id: correlationKeyRef }));
  return {
    ...chosen,
    bindings: subscription.bindings.filter((binding) =>
      kept.has(binding.correlationPropertyRef),
    ),
  };
}

export interface ChangeBindingParams {
  readonly subscription: CorrelationSubscription;
  readonly propertyId: string;
  readonly change: (
    binding: CorrelationPropertyBinding,
  ) => CorrelationPropertyBinding;
}

/** Muda o vínculo que vale para a propriedade, o primeiro dela. */
export function changeBinding({
  subscription,
  propertyId,
  change,
}: ChangeBindingParams): CorrelationSubscription {
  const position = subscription.bindings.findIndex(
    (binding) => binding.correlationPropertyRef === propertyId,
  );
  return {
    ...subscription,
    bindings: subscription.bindings.map((binding, index) =>
      index === position ? change(binding) : binding,
    ),
  };
}

export interface WriteBindingParams {
  readonly subscription: CorrelationSubscription;
  readonly propertyId: string;
  /** O id do vínculo, quando a propriedade ainda não tem um. */
  readonly id: string;
  readonly dataPath: string;
}

/**
 * A assinatura com a expressão da propriedade.
 *
 * WHY: o que se escreve na tela é CEL; o vínculo que veio noutra linguagem, que a plataforma não calcula, deixa de
 * declará-la, para a pessoa poder consertar o problema que a validação aponta.
 */
export function withBindingPath({
  subscription,
  propertyId,
  id,
  dataPath,
}: WriteBindingParams): CorrelationSubscription {
  const { bindings } = subscription;
  if (bindings.every((item) => item.correlationPropertyRef !== propertyId)) {
    const binding = { id, correlationPropertyRef: propertyId, dataPath };
    return { ...subscription, bindings: [...bindings, binding] };
  }
  return changeBinding({
    subscription,
    propertyId,
    change: ({ language, ...rest }) => ({
      ...rest,
      dataPath,
      ...(language !== undefined && isCelLanguage(language) && { language }),
    }),
  });
}

export interface RemoveBindingParams {
  readonly subscription: CorrelationSubscription;
  readonly position: number;
}

export function withoutBinding({
  subscription,
  position,
}: RemoveBindingParams): CorrelationSubscription {
  return {
    ...subscription,
    bindings: subscription.bindings.filter((_, index) => index !== position),
  };
}
