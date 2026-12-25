/**
 * Por qual critério uma mensagem encontra a espera, tirado das declarações como a execução o tira.
 *
 * NOTE: a mensagem leva a chave quando todas as propriedades dela têm uma expressão em CEL para essa mensagem, e a chave
 * é calculada quando a assinatura tem um vínculo em CEL para cada propriedade. O que a validação aponta fica de fora.
 */
import { isCelLanguage } from './correlation';
import type {
  CorrelationKey,
  CorrelationProperty,
  Declarations,
} from './declarations';

/** `name` casa só pelo nome; `key`, pelo valor que a execução já tem na chave; `predicate`, pelos dados dela. */
export type WaitCriterion = 'name' | 'key' | 'predicate';

export interface MessageCriterion {
  readonly criterion: WaitCriterion;
  /** As chaves que as mensagens preenchem. */
  readonly learnedKeys: readonly CorrelationKey[];
  /** As chaves que o processo calcula pelos dados dele. */
  readonly calculatedKeys: readonly CorrelationKey[];
}

interface CompleteKeyParams {
  readonly key: CorrelationKey;
  readonly declarations: Declarations;
  /** A expressão de onde sai o valor da propriedade; `undefined` quando ela não tem uma. */
  readonly expressionOf: (
    property: CorrelationProperty,
  ) => ValueExpression | undefined;
}

interface ValueExpression {
  readonly text: string;
  readonly language?: string;
}

function isWritten(expression: ValueExpression | undefined): boolean {
  return (
    expression !== undefined &&
    isCelLanguage(expression.language) &&
    expression.text.trim() !== ''
  );
}

/** A chave precisa de ao menos uma propriedade e de uma expressão para cada uma delas. */
function isComplete({
  key,
  declarations,
  expressionOf,
}: CompleteKeyParams): boolean {
  const refs = key.correlationPropertyRefs;
  return (
    refs.length > 0 &&
    refs.every((ref) => {
      const property = declarations.correlationProperties.find(
        ({ id }) => id === ref,
      );
      return property !== undefined && isWritten(expressionOf(property));
    })
  );
}

/** Os ids das chaves que o processo calcula pelos dados dele. */
export function calculatedKeyIds(
  declarations: Declarations,
): ReadonlySet<string> {
  const calculated = new Set<string>();
  for (const subscription of declarations.correlationSubscriptions) {
    const key = declarations.correlationKeys.find(
      ({ id }) => id === subscription.correlationKeyRef,
    );
    const expressionOf = (property: CorrelationProperty) => {
      const binding = subscription.bindings.find(
        (candidate) => candidate.correlationPropertyRef === property.id,
      );
      return binding && { text: binding.dataPath, language: binding.language };
    };
    if (key !== undefined && isComplete({ key, declarations, expressionOf })) {
      calculated.add(key.id);
    }
  }
  return calculated;
}

export interface MessageCriterionParams {
  readonly messageRef: string;
  readonly declarations: Declarations;
}

/** O critério de quem espera a mensagem: basta uma chave calculada entre as que ela leva para ser por predicado. */
export function messageCriterion({
  messageRef,
  declarations,
}: MessageCriterionParams): MessageCriterion {
  const calculated = calculatedKeyIds(declarations);
  const expressionOf = (property: CorrelationProperty) => {
    const expression = property.retrievalExpressions.find(
      (candidate) => candidate.messageRef === messageRef,
    );
    return (
      expression && {
        text: expression.messagePath,
        language: expression.language,
      }
    );
  };
  const learnedKeys: CorrelationKey[] = [];
  const calculatedKeys: CorrelationKey[] = [];
  for (const key of declarations.correlationKeys) {
    if (isComplete({ key, declarations, expressionOf })) {
      const keys = calculated.has(key.id) ? calculatedKeys : learnedKeys;
      keys.push(key);
    }
  }
  return {
    criterion: criterionOf({ learnedKeys, calculatedKeys }),
    learnedKeys,
    calculatedKeys,
  };
}

export interface PredicateReachParams {
  readonly messageName: string;
  readonly declarations: Declarations;
  /** Diz se a chave já tem valor na execução ou na simulação. */
  readonly hasValue: (keyId: string) => boolean;
}

/**
 * A mensagem chega agora a todas as esperas dela, e não só a uma.
 *
 * NOTE: a chave calculada só casa quando o dado de onde ela sai já existe; antes disso, a mensagem é só da etapa a que
 * foi endereçada.
 */
export function reachesEveryWait({
  messageName,
  declarations,
  hasValue,
}: PredicateReachParams): boolean {
  const message = declarations.messages.find(
    ({ name }) => name === messageName,
  );
  if (message === undefined) {
    return false;
  }
  const { calculatedKeys } = messageCriterion({
    messageRef: message.id,
    declarations,
  });
  return calculatedKeys.some(({ id }) => hasValue(id));
}

function criterionOf({
  learnedKeys,
  calculatedKeys,
}: Omit<MessageCriterion, 'criterion'>): WaitCriterion {
  if (calculatedKeys.length > 0) {
    return 'predicate';
  }
  return learnedKeys.length > 0 ? 'key' : 'name';
}
