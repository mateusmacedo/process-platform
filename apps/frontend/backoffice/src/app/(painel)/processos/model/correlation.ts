/**
 * A correlação declarada no processo: os dados de negócio que as mensagens levam (propriedades) e o conjunto deles que
 * diz de qual execução é a mensagem (chaves), com o nome de cada um e onde cada definição é usada.
 */
import {
  type CorrelationKey,
  type CorrelationProperty,
  type Declarations,
  type ItemProperty,
  propertiesOf,
  type RetrievalExpression,
} from './declarations';
import { messageStructure } from './event-types';
import { MESSAGE_ROOT } from './expression-roots';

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
  return SIMPLE_KEY_TYPES.some((known) => known === type);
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

/** O campo que a expressão lê, quando ela é só a leitura de um campo. */
export function readField(expression: string): string | undefined {
  const [root, field, ...rest] = expression.trim().split('.');
  return root === MESSAGE_ROOT && rest.length === 0 ? field : undefined;
}

export function fieldExpression(field: string): string {
  return `${MESSAGE_ROOT}.${field}`;
}

export interface MessageFieldsParams {
  readonly messageRef: string;
  readonly declarations: Declarations;
}

/** Os campos que a expressão pode ler: os da estrutura da mensagem, nenhum quando ela não leva dados. */
export function messageFields(
  params: MessageFieldsParams,
): readonly ItemProperty[] {
  const structure = messageStructure(params);
  return structure === undefined ? [] : propertiesOf(structure);
}

/** Os ids das propriedades e das chaves: no documento inteiro, o id não se repete. */
export function correlationIds(declarations: Declarations): readonly string[] {
  const { correlationProperties, correlationKeys } = declarations;
  return [...correlationProperties, ...correlationKeys].map(({ id }) => id);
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

export interface CorrelationUsageParams {
  readonly declarations: Declarations;
  /** O id da definição que talvez esteja em uso. */
  readonly id: string;
}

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

/** As chaves de que a propriedade faz parte. */
export function propertyUsage(params: CorrelationUsageParams): string[] {
  const { declarations, id } = params;
  return declarations.correlationKeys
    .filter((key) => key.correlationPropertyRefs.includes(id))
    .map((key) => `chave de correlação "${correlationName(key)}"`);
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
