import type { BlockData } from './blocks';
import type { Declarations, ItemDefinition } from './declarations';

export interface DataObjectParams {
  readonly data: Pick<BlockData, 'collection' | 'itemRef'>;
  readonly declarations: Declarations;
}

/** O item das definições que o objeto de dados representa; ausente sem item ou com um que não existe mais. */
export function representedItem({
  data,
  declarations,
}: DataObjectParams): ItemDefinition | undefined {
  return declarations.itemDefinitions.find((item) => item.id === data.itemRef);
}

/**
 * Se o objeto de dados é uma lista: pela marca do item que ele representa ou, sem item, pela marca dele.
 *
 * WHY: o BPMN exige que as duas marcas sejam iguais, e é o item que diz a forma do dado.
 */
export function isDataList(params: DataObjectParams): boolean {
  const { collection } = representedItem(params) ?? params.data;
  return collection === true;
}
