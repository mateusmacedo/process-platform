import {
  type ItemDefinition,
  type ItemProperty,
  type ItemStructure,
  type ListItemSchema,
  type ObjectProperty,
  type PropertyType,
  propertyOf,
  type StructureProperty,
  schemaOf,
} from './declarations';

/**
 * Os limites que o `process` cobra da estrutura de um item de dados.
 *
 * NOTE: a raiz conta como um grupo e como o primeiro nível, e o total inclui os campos dos grupos e das listas.
 */
export const STRUCTURE_LIMITS = {
  fieldsPerGroup: 30,
  totalFields: 200,
  levels: 5,
  title: 80,
  options: 50,
  optionLength: 80,
} as const;

/** Os campos que um grupo guarda, num campo do tipo grupo ou em cada item de uma lista. */
export interface GroupItem {
  readonly type: 'group';
  readonly fields: readonly StructureField[];
  /** O documento recusa campo fora dos declarados (`additionalProperties: false`). */
  readonly closed: boolean;
}

/** Um valor simples em cada item de uma lista. */
export interface ValueItem {
  readonly type: PropertyType;
  readonly options: readonly string[];
}

export type ListItem = ValueItem | GroupItem;

interface NamedField {
  readonly name: string;
  readonly title: string;
  readonly required: boolean;
}

export interface GroupField extends NamedField, GroupItem {}

export interface ListField extends NamedField {
  readonly type: 'list';
  readonly item: ListItem;
}

/** Um campo da estrutura como a tela o edita: valor simples, grupo de campos ou lista. */
export type StructureField = ItemProperty | GroupField | ListField;

interface FieldParams {
  readonly name: string;
  readonly schema: StructureProperty;
  readonly required: boolean;
}

function contentOf(schema: Omit<ObjectProperty, 'title'>): GroupItem {
  return {
    type: 'group',
    fields: fieldsOf(schema),
    closed: schema.additionalProperties === false,
  };
}

function listItemOf(schema: ListItemSchema): ListItem {
  if (schema.type === 'object') {
    return contentOf(schema);
  }
  const { type, options } = propertyOf({ name: '', schema, required: false });
  return { type, options };
}

function fieldOf({ name, schema, required }: FieldParams): StructureField {
  if (schema.type === 'object') {
    return { name, title: schema.title ?? '', required, ...contentOf(schema) };
  }
  if (schema.type === 'array') {
    return {
      type: 'list',
      name,
      title: schema.title ?? '',
      required,
      item: listItemOf(schema.items),
    };
  }
  return propertyOf({ name, schema, required });
}

/** Os campos de um objeto do documento, com os grupos e as listas de dentro, na ordem em que ele os declara. */
export function fieldsOf(
  group: Pick<ObjectProperty, 'properties' | 'required'>,
): readonly StructureField[] {
  const required = new Set(group.required ?? []);
  const fields: StructureField[] = [];
  for (const [name, schema] of Object.entries(group.properties ?? {})) {
    fields.push(fieldOf({ name, schema, required: required.has(name) }));
  }
  return fields;
}

/** Todos os campos da estrutura do item, inclusive os grupos e as listas; nenhum sem o item ou sem a estrutura dele. */
export function structureFieldsOf(
  item: ItemDefinition | undefined,
): readonly StructureField[] {
  return item?.structure === undefined ? [] : fieldsOf(item.structure);
}

type GroupMembers = Required<Pick<ObjectProperty, 'type' | 'properties'>> &
  Pick<ObjectProperty, 'required'>;

function membersOf(fields: readonly StructureField[]): GroupMembers {
  const properties = Object.fromEntries(
    fields.map((field) => [field.name, schemaOfField(field)]),
  );
  const required = fields
    .filter((field) => field.required)
    .map((field) => field.name);
  return {
    type: 'object',
    properties,
    ...(required.length === 0 ? {} : { required }),
  };
}

function schemaOfGroup(group: GroupItem): Omit<ObjectProperty, 'title'> {
  return {
    ...membersOf(group.fields),
    ...(group.closed ? { additionalProperties: false as const } : {}),
  };
}

function schemaOfItem(item: ListItem): ListItemSchema {
  if (item.type === 'group') {
    return schemaOfGroup(item);
  }
  return schemaOf({ name: '', title: '', required: false, ...item });
}

function schemaOfField(field: StructureField): StructureProperty {
  if (field.type !== 'group' && field.type !== 'list') {
    return schemaOf(field);
  }
  const title = field.title === '' ? {} : { title: field.title };
  if (field.type === 'group') {
    return { ...schemaOfGroup(field), ...title };
  }
  return { type: 'array', ...title, items: schemaOfItem(field.item) };
}

const EMPTY_STRUCTURE: ItemStructure = { type: 'object', properties: {} };

export interface FieldsWriting {
  readonly item: ItemDefinition;
  readonly fields: readonly StructureField[];
}

/** O item com a estrutura dos campos dados; o que ela tinha além deles fica, e sem nenhum campo ela sai do item. */
export function withStructureFields(writing: FieldsWriting): ItemDefinition {
  const { item, fields } = writing;
  const { structure, ...rest } = item;
  if (fields.length === 0) {
    return rest;
  }
  const { required: _previous, ...kept } = structure ?? EMPTY_STRUCTURE;
  return { ...rest, structure: { ...kept, ...membersOf(fields) } };
}

/** Os campos de dentro: os do grupo ou os do grupo que cada item da lista guarda; nenhum no campo simples. */
export function innerFieldsOf(
  field: StructureField,
): readonly StructureField[] {
  if (field.type === 'group') {
    return field.fields;
  }
  if (field.type === 'list' && field.item.type === 'group') {
    return field.item.fields;
  }
  return [];
}

/** O campo guarda outros campos: é um grupo ou uma lista de grupos. */
export function holdsFields(field: StructureField): boolean {
  if (field.type === 'list') {
    return field.item.type === 'group';
  }
  return field.type === 'group';
}

/** Quantos campos há, contados os de dentro dos grupos e das listas. */
export function countFields(fields: readonly StructureField[]): number {
  let total = 0;
  for (const field of fields) {
    total += 1 + countFields(innerFieldsOf(field));
  }
  return total;
}
