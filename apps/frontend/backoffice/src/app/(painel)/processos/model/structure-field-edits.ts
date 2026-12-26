import type { PropertyType } from './declarations';
import {
  type ListItem,
  STRUCTURE_LIMITS,
  type StructureField,
} from './structure-fields';

/** O que cada item de uma lista pode ser. */
export type ListItemType = ListItem['type'];

/** O que um campo da estrutura pode ser. */
export type FieldType = StructureField['type'];

const SIMPLE_TYPES: readonly PropertyType[] = [
  'text',
  'date',
  'choice',
  'number',
  'boolean',
];

interface OfferedTypesParams {
  /** O nível do campo; os da raiz são o primeiro. */
  readonly level: number;
  /** O tipo de hoje, que continua na lista mesmo fora do limite. */
  readonly current: FieldType;
}

/** Se um grupo neste nível ainda pode ter campos dentro. */
export function groupFits(level: number): boolean {
  return level < STRUCTURE_LIMITS.levels;
}

/** Os tipos que cada item de uma lista deste nível pode ter. */
export function listItemTypes(
  params: OfferedTypesParams,
): readonly ListItemType[] {
  const { level, current } = params;
  return groupFits(level) || current === 'group'
    ? [...SIMPLE_TYPES, 'group']
    : SIMPLE_TYPES;
}

/** Os tipos que um campo deste nível pode ter. */
export function fieldTypes(params: OfferedTypesParams): readonly FieldType[] {
  return [...listItemTypes(params), 'list'];
}

/** O campo novo, de texto. */
export function newField(name: string): StructureField {
  return { name, title: '', type: 'text', options: [], required: false };
}

/** WHY: o `process` recusa o documento com um campo de opção sem nenhuma opção; o tipo novo já nasce com uma. */
export function listItemOfType(type: ListItemType): ListItem {
  if (type === 'group') {
    return { type, fields: [], closed: false };
  }
  return { type, options: type === 'choice' ? ['Opção 1'] : [] };
}

export interface FieldRetyping {
  readonly field: StructureField;
  readonly type: FieldType;
}

/** O campo com outro tipo: ficam o nome, o título e a obrigação, e o que era só do tipo de antes sai. */
export function retypedField({ field, type }: FieldRetyping): StructureField {
  const { name, title, required } = field;
  if (type === 'list') {
    return { type, name, title, required, item: listItemOfType('text') };
  }
  return { name, title, required, ...listItemOfType(type) };
}

export interface InnerFieldsWriting {
  readonly field: StructureField;
  readonly fields: readonly StructureField[];
}

/** O campo com outros campos dentro; o campo que não guarda campos fica como está. */
export function withInnerFields(writing: InnerFieldsWriting): StructureField {
  const { field, fields } = writing;
  if (field.type === 'group') {
    return { ...field, fields };
  }
  if (field.type === 'list' && field.item.type === 'group') {
    return { ...field, item: { ...field.item, fields } };
  }
  return field;
}
