/** Edição das propriedades e das chaves de correlação do processo, sempre devolvendo uma cópia. */

import { messageFields, readField } from './correlation';
import { numberedName, type RemoveParams } from './declaration-edits';
import type {
  CorrelationKey,
  CorrelationProperty,
  Declarations,
  MessageDeclaration,
  RetrievalExpression,
} from './declarations';

const BASE_PROPERTY_NAME = 'propriedade';
const BASE_KEY_NAME = 'chave';

interface Named {
  readonly id: string;
  readonly name?: string;
}

function freeName(base: string, existing: readonly Named[]): string {
  const taken = new Set(existing.map((element) => element.name ?? ''));
  return numberedName({ base, taken });
}

export interface NewCorrelationParams {
  readonly declarations: Declarations;
  readonly id: string;
}

/** Uma propriedade nova, com um nome que nenhuma outra usa e ainda sem expressão. */
export function addCorrelationProperty(
  params: NewCorrelationParams,
): Declarations {
  const { declarations, id } = params;
  const existing = declarations.correlationProperties;
  const name = freeName(BASE_PROPERTY_NAME, existing);
  return {
    ...declarations,
    correlationProperties: [
      ...existing,
      { id, name, retrievalExpressions: [] },
    ],
  };
}

export interface ChangeCorrelationPropertyParams extends NewCorrelationParams {
  readonly change: (property: CorrelationProperty) => CorrelationProperty;
}

export function changeCorrelationProperty(
  params: ChangeCorrelationPropertyParams,
): Declarations {
  const { declarations, id, change } = params;
  return {
    ...declarations,
    correlationProperties: declarations.correlationProperties.map((property) =>
      property.id === id ? change(property) : property,
    ),
  };
}

export function removeCorrelationProperty({
  declarations,
  id,
}: RemoveParams): Declarations {
  return {
    ...declarations,
    correlationProperties: declarations.correlationProperties.filter(
      (property) => property.id !== id,
    ),
  };
}

/** Uma chave nova, com um nome que nenhuma outra usa e ainda sem propriedades. */
export function addCorrelationKey(params: NewCorrelationParams): Declarations {
  const { declarations, id } = params;
  const existing = declarations.correlationKeys;
  const name = freeName(BASE_KEY_NAME, existing);
  return {
    ...declarations,
    correlationKeys: [...existing, { id, name, correlationPropertyRefs: [] }],
  };
}

export interface ChangeCorrelationKeyParams extends NewCorrelationParams {
  readonly change: (key: CorrelationKey) => CorrelationKey;
}

export function changeCorrelationKey(
  params: ChangeCorrelationKeyParams,
): Declarations {
  const { declarations, id, change } = params;
  return {
    ...declarations,
    correlationKeys: declarations.correlationKeys.map((key) =>
      key.id === id ? change(key) : key,
    ),
  };
}

export function removeCorrelationKey({
  declarations,
  id,
}: RemoveParams): Declarations {
  return {
    ...declarations,
    correlationKeys: declarations.correlationKeys.filter(
      (key) => key.id !== id,
    ),
  };
}

export interface FreeMessagesParams {
  readonly property: CorrelationProperty;
  readonly messages: readonly MessageDeclaration[];
}

/** As mensagens de que a propriedade ainda não tira o valor: cada mensagem tem uma expressão só. */
export function freeMessages({
  property,
  messages,
}: FreeMessagesParams): readonly MessageDeclaration[] {
  const read = new Set(
    property.retrievalExpressions.map((expression) => expression.messageRef),
  );
  return messages.filter((message) => !read.has(message.id));
}

export interface NewExpressionParams {
  readonly property: CorrelationProperty;
  readonly id: string;
  readonly messageRef: string;
}

/** A propriedade com a expressão de mais uma mensagem, ainda por escrever. */
export function withExpression({
  property,
  id,
  messageRef,
}: NewExpressionParams): CorrelationProperty {
  return {
    ...property,
    retrievalExpressions: [
      ...property.retrievalExpressions,
      { id, messageRef, messagePath: '' },
    ],
  };
}

export interface ChangeExpressionParams {
  readonly property: CorrelationProperty;
  /** WHY: o documento aceita a expressão sem id e a mensagem repetida; só a posição a identifica. */
  readonly position: number;
  readonly change: (expression: RetrievalExpression) => RetrievalExpression;
}

export function changeExpression({
  property,
  position,
  change,
}: ChangeExpressionParams): CorrelationProperty {
  return {
    ...property,
    retrievalExpressions: property.retrievalExpressions.map(
      (expression, index) =>
        index === position ? change(expression) : expression,
    ),
  };
}

export interface ChooseMessageParams {
  readonly expression: RetrievalExpression;
  readonly messageRef: string;
  readonly declarations: Declarations;
}

/** A expressão sobre outra mensagem; a leitura de um campo que a mensagem nova não tem sai. */
export function withMessage({
  expression,
  messageRef,
  declarations,
}: ChooseMessageParams): RetrievalExpression {
  const field = readField(expression.messagePath);
  const fields = messageFields({ messageRef, declarations });
  const lost =
    field !== undefined && fields.every((property) => property.name !== field);
  return {
    ...expression,
    messageRef,
    messagePath: lost ? '' : expression.messagePath,
  };
}

const CEL_LANGUAGES: readonly (string | undefined)[] = [
  undefined,
  'cel',
  'urn:process-platform:expression:cel',
];

export interface WriteExpressionParams {
  readonly expression: RetrievalExpression;
  readonly messagePath: string;
}

/**
 * A expressão com outro texto.
 *
 * WHY: o que se escreve na tela é CEL; a expressão que veio noutra linguagem, que a plataforma não calcula, deixa de
 * declará-la, para a pessoa poder consertar o problema que a validação aponta.
 */
export function withPath({
  expression,
  messagePath,
}: WriteExpressionParams): RetrievalExpression {
  const { language, ...rest } = expression;
  const written = { ...rest, messagePath };
  return language === undefined || !CEL_LANGUAGES.includes(language)
    ? written
    : { ...written, language };
}

export type RemoveExpressionParams = Omit<ChangeExpressionParams, 'change'>;

export function withoutExpression({
  property,
  position,
}: RemoveExpressionParams): CorrelationProperty {
  return {
    ...property,
    retrievalExpressions: property.retrievalExpressions.filter(
      (_expression, index) => index !== position,
    ),
  };
}

export interface KeyPropertyParams {
  readonly key: CorrelationKey;
  readonly propertyId: string;
  readonly included: boolean;
}

/** A chave com a propriedade, uma vez só e no fim, ou sem ela. */
export function withKeyProperty({
  key,
  propertyId,
  included,
}: KeyPropertyParams): CorrelationKey {
  const others = key.correlationPropertyRefs.filter(
    (ref) => ref !== propertyId,
  );
  return {
    ...key,
    correlationPropertyRefs: included ? [...others, propertyId] : others,
  };
}
