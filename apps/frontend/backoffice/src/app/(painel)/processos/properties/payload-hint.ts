import type { GroupItem, StructureField } from '../model/structure-fields';

const SOURCE = 'etapas.pedido';

/** WHY: o exemplo mostra a forma da expressão; com todos os campos da estrutura, ele não caberia no painel. */
const SHOWN_FIELDS = 2;

function exampleOf(field: StructureField): string {
  return field.type === 'group'
    ? objectExample(field)
    : `${SOURCE}.${field.name}`;
}

function objectExample({ fields }: GroupItem): string {
  const members = fields
    .slice(0, SHOWN_FIELDS)
    .map((inner) => `'${inner.name}': ${exampleOf(inner)}`);
  return `{${members.join(', ')}}`;
}

/** O que a expressão de um grupo ou de uma lista devolve, com um exemplo da própria estrutura; nada no campo simples. */
export function payloadHint(field: StructureField): string | undefined {
  if (field.type === 'group') {
    return `A expressão devolve o objeto inteiro, como ${objectExample(field)}.`;
  }
  if (field.type !== 'list') {
    return undefined;
  }
  return field.item.type === 'group'
    ? `A expressão devolve a lista inteira, com um objeto por item, como [${objectExample(field.item)}].`
    : `A expressão devolve a lista inteira, como ${exampleOf(field)}.`;
}
