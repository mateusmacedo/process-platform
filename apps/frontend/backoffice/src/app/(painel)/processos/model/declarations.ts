/**
 * As definições do processo, o que o `Definitions` do BPMN guarda além do desenho: estruturas de dados, erros e
 * definições de evento reutilizáveis, no formato do membro `declarations` do documento.
 */

export const TYPE_LANGUAGE = 'https://json-schema.org/draft/2020-12/schema';

export type ItemKind = 'information' | 'physical';

/** O tipo de um campo da estrutura, como a tela o mostra. */
export type PropertyType = 'text' | 'date' | 'choice' | 'number' | 'boolean';

export interface DocumentationEntry {
  readonly text: string;
  readonly textFormat?: string;
}

/** O que todo elemento declarado carrega, o `BaseElement` do BPMN. */
export interface BaseElement {
  readonly id: string;
  readonly documentation?: readonly DocumentationEntry[];
  readonly extensionElements?: Readonly<Record<string, unknown>>;
}

/** Um campo no recorte de JSON Schema do documento. */
export interface SchemaProperty {
  readonly type: 'string' | 'number' | 'boolean';
  readonly title?: string;
  readonly format?: 'date';
  readonly enum?: readonly string[];
  readonly default?: unknown;
}

export interface ItemStructure {
  readonly $schema?: string;
  readonly type: 'object';
  readonly additionalProperties?: false;
  readonly properties: Readonly<Record<string, SchemaProperty>>;
  readonly required?: readonly string[];
}

export interface ItemDefinition extends BaseElement {
  readonly kind?: ItemKind;
  readonly collection?: boolean;
  /** Ausente no item sem estrutura declarada. */
  readonly structure?: ItemStructure;
}

export interface ErrorDeclaration extends BaseElement {
  readonly name: string;
  /** Obrigatório para o erro que um evento lança. */
  readonly errorCode?: string;
  /** A estrutura da carga que o erro leva. */
  readonly structureRef?: string;
}

export interface ErrorEventDefinition extends BaseElement {
  readonly type: 'error';
  /** Sem erro escolhido, a captura vale para qualquer erro. */
  readonly errorRef?: string;
}

export type EventDefinition = ErrorEventDefinition;

export interface Declarations {
  readonly itemDefinitions: readonly ItemDefinition[];
  readonly errors: readonly ErrorDeclaration[];
  /** As definições de evento reutilizáveis, que os eventos referem por id. */
  readonly eventDefinitions: readonly EventDefinition[];
}

export const EMPTY_DECLARATIONS: Declarations = {
  itemDefinitions: [],
  errors: [],
  eventDefinitions: [],
};

export function isEmptyDeclarations(declarations: Declarations): boolean {
  return (
    declarations.itemDefinitions.length === 0 &&
    declarations.errors.length === 0 &&
    declarations.eventDefinitions.length === 0
  );
}

/** Um campo da estrutura como a tela o edita, com o nome junto. */
export interface ItemProperty {
  readonly name: string;
  readonly title: string;
  readonly type: PropertyType;
  readonly options: readonly string[];
  readonly required: boolean;
  readonly defaultValue?: unknown;
}

function propertyType(schema: SchemaProperty): PropertyType {
  if (schema.type === 'number') {
    return 'number';
  }
  if (schema.type === 'boolean') {
    return 'boolean';
  }
  if (schema.format === 'date') {
    return 'date';
  }
  return schema.enum === undefined ? 'text' : 'choice';
}

/** Os campos da estrutura, na ordem em que o documento os declara. */
export function propertiesOf(item: ItemDefinition): readonly ItemProperty[] {
  const structure = item.structure;
  if (structure === undefined) {
    return [];
  }
  const required = new Set(structure.required ?? []);
  return Object.entries(structure.properties).map(([name, schema]) => ({
    name,
    title: schema.title ?? '',
    type: propertyType(schema),
    options: schema.enum ?? [],
    required: required.has(name),
    defaultValue: schema.default,
  }));
}

function schemaType(type: PropertyType): SchemaProperty['type'] {
  if (type === 'number') {
    return 'number';
  }
  return type === 'boolean' ? 'boolean' : 'string';
}

function schemaOf(property: ItemProperty): SchemaProperty {
  const { title, type, options, defaultValue } = property;
  return {
    type: schemaType(type),
    ...(title === '' ? {} : { title }),
    ...(type === 'date' ? { format: 'date' as const } : {}),
    ...(type === 'choice' ? { enum: options } : {}),
    ...(defaultValue === undefined ? {} : { default: defaultValue }),
  };
}

/** O item com a estrutura dos campos dados; o que a estrutura tinha além dos campos fica. */
export function withProperties(
  item: ItemDefinition,
  properties: readonly ItemProperty[],
): ItemDefinition {
  const written = Object.fromEntries(
    properties.map((property) => [property.name, schemaOf(property)]),
  );
  const required = properties
    .filter((property) => property.required)
    .map((property) => property.name);
  const { required: _previous, ...rest } = item.structure ?? {
    type: 'object' as const,
    properties: {},
  };
  return {
    ...item,
    structure: {
      ...rest,
      type: 'object',
      properties: written,
      ...(required.length === 0 ? {} : { required }),
    },
  };
}

/** O que um evento carrega de definições, como o bloco do canvas as guarda. */
export interface EventCarrier {
  readonly eventDefinitions?: readonly EventDefinition[];
  readonly eventDefinitionRefs?: readonly string[];
}

/** O bloco lança ou captura por definição de evento. */
export function hasEventDefinitions(carrier: EventCarrier): boolean {
  return (
    (carrier.eventDefinitions?.length ?? 0) > 0 ||
    (carrier.eventDefinitionRefs?.length ?? 0) > 0
  );
}

/**
 * As definições do evento na ordem em que valem: as contidas nele e depois as referidas, como o processo as lê; a
 * referência ao que o processo não declara fica de fora.
 */
export function definitionsOf(
  carrier: EventCarrier,
  declarations: Declarations,
): readonly EventDefinition[] {
  const definitions = [...(carrier.eventDefinitions ?? [])];
  for (const ref of carrier.eventDefinitionRefs ?? []) {
    const found = declarations.eventDefinitions.find(
      (definition) => definition.id === ref,
    );
    if (found !== undefined) {
      definitions.push(found);
    }
  }
  return definitions;
}

export function errorOf(
  definition: EventDefinition,
  declarations: Declarations,
): ErrorDeclaration | undefined {
  return declarations.errors.find((error) => error.id === definition.errorRef);
}

/** A estrutura da carga que a definição leva, quando o erro dela tem uma. */
export function structureOf(
  definition: EventDefinition,
  declarations: Declarations,
): ItemDefinition | undefined {
  const error = errorOf(definition, declarations);
  return declarations.itemDefinitions.find(
    (item) => item.id === error?.structureRef,
  );
}

/** O nome do erro da definição como a tela o mostra: sem erro escolhido, a definição vale para qualquer um. */
export function definitionErrorName(
  definition: EventDefinition,
  declarations: Declarations,
): string {
  if (definition.errorRef === undefined) {
    return 'qualquer erro';
  }
  const error = errorOf(definition, declarations);
  if (error === undefined) {
    return 'erro que não existe';
  }
  return error.name.trim() === '' ? 'erro sem nome' : error.name;
}

/** Os nomes dos erros do evento, na ordem das definições. */
export function errorNames(
  carrier: EventCarrier,
  declarations: Declarations,
): string {
  return definitionsOf(carrier, declarations)
    .map((definition) => definitionErrorName(definition, declarations))
    .join(', ');
}

export interface ReusableLabelParams {
  readonly declarations: Declarations;
  readonly definitionId: string;
}

/** Como a tela chama uma definição reutilizável: a posição dela na lista e o erro que ela pega. */
export function reusableDefinitionLabel({
  declarations,
  definitionId,
}: ReusableLabelParams): string {
  const index = declarations.eventDefinitions.findIndex(
    (definition) => definition.id === definitionId,
  );
  const definition = declarations.eventDefinitions[index];
  if (definition === undefined) {
    return 'Definição que não existe';
  }
  const name = definitionErrorName(definition, declarations);
  return `Definição reutilizável ${index + 1}: ${name}`;
}
