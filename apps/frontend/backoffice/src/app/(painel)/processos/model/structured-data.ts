import type { OfferedData, OfferedType } from './data-catalog';
import type { ItemDefinition, PropertyType } from './declarations';
import {
  type ListField,
  type StructureField,
  structureFieldsOf,
} from './structure-fields';
import { type LeafField, leafPaths } from './structure-paths';

const VALUE_DATA_TYPE: Readonly<Record<PropertyType, OfferedType>> = {
  text: 'text',
  date: 'date',
  choice: 'choice',
  number: 'number',
  boolean: 'checkbox',
};

function isSimple(field: StructureField): boolean {
  return field.type !== 'group' && field.type !== 'list';
}

/** Cada item abre uma instância da etapa que se repete: um texto, um número ou uma linha só com valores simples. */
function isRepeatable({ item }: ListField): boolean {
  return item.type === 'group'
    ? item.fields.every(isSimple)
    : item.type !== 'boolean';
}

type OfferedValue = Pick<OfferedData, 'type' | 'options' | 'payloadList'>;

function offeredValueOf(field: LeafField): OfferedValue {
  if (field.type === 'list') {
    return { type: 'list', payloadList: { repeatable: isRepeatable(field) } };
  }
  const type = VALUE_DATA_TYPE[field.type];
  return field.type === 'choice' ? { type, options: field.options } : { type };
}

/**
 * Os dados que uma carga oferece: cada valor simples pelo caminho inteiro, como `cliente.nome`, e cada lista inteira;
 * nenhum na carga sem estrutura.
 */
export function structuredData(
  item: ItemDefinition | undefined,
): readonly OfferedData[] {
  return leafPaths(structureFieldsOf(item)).map(({ path, label, field }) => ({
    key: path,
    label,
    ...offeredValueOf(field),
  }));
}
