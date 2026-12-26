/**
 * A correlação declarada no processo: os dados de negócio que as mensagens levam (propriedades), o conjunto deles que
 * diz de qual execução é a mensagem (chaves) e as chaves que o processo calcula pelos dados dele (assinaturas), com o
 * nome de cada um e onde cada definição é usada.
 */
import type {
  CorrelationKey,
  CorrelationProperty,
  CorrelationSubscription,
  Declarations,
  RetrievalExpression,
} from './declarations';
import { messageStructure } from './event-types';
import { MESSAGE_ROOT } from './expression-roots';
import { type StructureField, structureFieldsOf } from './structure-fields';
import { type FieldPath, fieldPaths } from './structure-paths';

export type SimpleKeyType = 'text' | 'number' | 'date' | 'boolean';

export const SIMPLE_KEY_TYPE_LABEL: Readonly<Record<SimpleKeyType, string>> = {
  text: 'Texto',
  number: 'Número',
  date: 'Data',
  boolean: 'Sim ou não',
};

export const SIMPLE_KEY_TYPES = Object.keys(
  SIMPLE_KEY_TYPE_LABEL,
) as readonly SimpleKeyType[];

export function isSimpleKeyType(type: string): type is SimpleKeyType {
  return (SIMPLE_KEY_TYPES as readonly string[]).includes(type);
}

/** O id da estrutura que dá o tipo da propriedade; `undefined` com um tipo simples ou sem tipo. */
export function typeStructureRef(
  property: CorrelationProperty,
): string | undefined {
  const { type } = property;
  return type === undefined || isSimpleKeyType(type) ? undefined : type;
}

/** O nome da propriedade ou da chave; sem nome, o id, como o `process` a chama nos problemas. */
export function correlationName(
  element: CorrelationProperty | CorrelationKey,
): string {
  return element.name?.trim() || element.id;
}

export interface CorrelationElementParams {
  readonly declarations: Declarations;
  readonly id: string;
}

/** O nome da propriedade; da que não existe mais, o id. */
export function propertyName({
  declarations,
  id,
}: CorrelationElementParams): string {
  const property = declarations.correlationProperties.find(
    (candidate) => candidate.id === id,
  );
  return property === undefined ? id : correlationName(property);
}

/** Os ids das propriedades da chave, na ordem dela e uma vez cada; nenhum quando a chave não existe. */
export function keyProperties({
  declarations,
  id,
}: CorrelationElementParams): readonly string[] {
  const key = declarations.correlationKeys.find(
    (candidate) => candidate.id === id,
  );
  return [...new Set(key?.correlationPropertyRefs)];
}

export interface SubscriptionNameParams {
  readonly subscription: CorrelationSubscription;
  readonly declarations: Declarations;
}

/** Como a tela chama a assinatura, que não tem nome: pela chave que ela calcula, ou pelo id da que não existe mais. */
export function subscriptionName({
  subscription,
  declarations,
}: SubscriptionNameParams): string {
  const { correlationKeyRef } = subscription;
  const key = declarations.correlationKeys.find(
    ({ id }) => id === correlationKeyRef,
  );
  return key === undefined ? correlationKeyRef : correlationName(key);
}

const CEL_LANGUAGES: ReadonlySet<string | undefined> = new Set([
  undefined,
  'cel',
  'urn:process-platform:expression:cel',
]);

/** A linguagem que a plataforma calcula; a expressão que não diz a dela está em CEL. */
export function isCelLanguage(language: string | undefined): boolean {
  return CEL_LANGUAGES.has(language);
}

const FIELD_READING = new RegExp(
  String.raw`^${MESSAGE_ROOT}\.(\w+(?:\.\w+)*)$`,
);

/** O caminho do campo que a expressão lê, como `cliente.codigo`, quando ela é só a leitura de um campo. */
export function readField(expression: string): string | undefined {
  return FIELD_READING.exec(expression.trim())?.[1];
}

export function fieldExpression(path: string): string {
  return `${MESSAGE_ROOT}.${path}`;
}

export interface MessageFieldsParams {
  readonly messageRef: string;
  readonly declarations: Declarations;
}

/** Os campos da estrutura da mensagem, inclusive os de dentro de um objeto; nenhum quando ela não leva dados. */
export function messageFields(
  params: MessageFieldsParams,
): readonly FieldPath[] {
  return fieldPaths(structureFieldsOf(messageStructure(params)));
}

type FieldType = StructureField['type'];

const SIMPLE_FIELD_TYPES: ReadonlySet<FieldType> = new Set([
  'text',
  'number',
  'boolean',
  'date',
  'choice',
]);

/** Os campos que cada tipo simples da propriedade aceita, como o `process` os confere na publicação. */
const FIELD_TYPES_OF: Readonly<Record<SimpleKeyType, ReadonlySet<FieldType>>> =
  {
    text: new Set(['text', 'choice', 'date']),
    number: new Set(['number']),
    date: new Set(['date', 'text']),
    boolean: new Set(['boolean']),
  };

function fieldTypesFor(property: CorrelationProperty): ReadonlySet<FieldType> {
  const { type } = property;
  if (type === undefined) {
    return SIMPLE_FIELD_TYPES;
  }
  return isSimpleKeyType(type) ? FIELD_TYPES_OF[type] : new Set(['group']);
}

export interface ServingFieldsParams {
  readonly property: CorrelationProperty;
  readonly fields: readonly FieldPath[];
}

/** Os campos que servem à propriedade: os simples do tipo dela ou, quando o tipo é uma estrutura, os objetos. */
export function servingFields({
  property,
  fields,
}: ServingFieldsParams): readonly FieldPath[] {
  const types = fieldTypesFor(property);
  return fields.filter(({ field }) => types.has(field.type));
}

/** Os ids das propriedades, das chaves e das assinaturas: no documento inteiro, o id não se repete. */
export function correlationIds(declarations: Declarations): readonly string[] {
  const { correlationProperties, correlationKeys, correlationSubscriptions } =
    declarations;
  return [
    ...correlationProperties,
    ...correlationKeys,
    ...correlationSubscriptions,
  ].map(({ id }) => id);
}

function propertyUses(
  declarations: Declarations,
  uses: (property: CorrelationProperty) => boolean,
): string[] {
  return declarations.correlationProperties
    .filter(uses)
    .map(
      (property) => `propriedade de correlação "${correlationName(property)}"`,
    );
}

/** Leva o id da definição que talvez esteja em uso. */
export type CorrelationUsageParams = CorrelationElementParams;

/** As propriedades que têm a estrutura como tipo. */
export function structureUsage(params: CorrelationUsageParams): string[] {
  const { declarations, id } = params;
  return propertyUses(
    declarations,
    (property) => typeStructureRef(property) === id,
  );
}

/** As propriedades que tiram um valor da mensagem. */
export function messageUsage(params: CorrelationUsageParams): string[] {
  const { declarations, id } = params;
  const readsMessage = (expression: RetrievalExpression) =>
    expression.messageRef === id;
  return propertyUses(declarations, (property) =>
    property.retrievalExpressions.some(readsMessage),
  );
}

function subscriptionUses(
  declarations: Declarations,
  uses: (subscription: CorrelationSubscription) => boolean,
): string[] {
  return declarations.correlationSubscriptions
    .filter(uses)
    .map(
      (subscription) =>
        `assinatura da chave "${subscriptionName({ subscription, declarations })}"`,
    );
}

/** As chaves de que a propriedade faz parte e as assinaturas que dizem de onde vem o valor dela. */
export function propertyUsage(params: CorrelationUsageParams): string[] {
  const { declarations, id } = params;
  const keys = declarations.correlationKeys
    .filter((key) => key.correlationPropertyRefs.includes(id))
    .map((key) => `chave de correlação "${correlationName(key)}"`);
  const bindsProperty = (subscription: CorrelationSubscription) =>
    subscription.bindings.some(
      (binding) => binding.correlationPropertyRef === id,
    );
  return [...keys, ...subscriptionUses(declarations, bindsProperty)];
}

/** As assinaturas que calculam a chave. */
export function keyUsage(params: CorrelationUsageParams): string[] {
  const { declarations, id } = params;
  return subscriptionUses(
    declarations,
    (subscription) => subscription.correlationKeyRef === id,
  );
}

export interface RenamedStructureParams {
  readonly declarations: Declarations;
  readonly from: string;
  readonly to: string;
}

/** As propriedades que tinham a estrutura como tipo passam a apontar para o id novo dela. */
export function withRenamedStructure(
  params: RenamedStructureParams,
): Declarations {
  const { declarations, from, to } = params;
  return {
    ...declarations,
    correlationProperties: declarations.correlationProperties.map((property) =>
      typeStructureRef(property) === from
        ? { ...property, type: to }
        : property,
    ),
  };
}
