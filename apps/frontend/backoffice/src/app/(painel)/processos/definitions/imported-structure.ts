import type { Graph } from '../model/blocks';
import { addItem } from '../model/declaration-edits';
import type {
  Declarations,
  ItemDefinition,
  ItemStructure,
} from '../model/declarations';
import { withDocumentation } from './definitions-types';

/** O que a pessoa aceitou trazer de um arquivo JSON Schema. */
export interface ImportedStructure {
  readonly structure: ItemStructure;
  readonly collection: boolean;
  /** A descrição do arquivo, quando a pessoa quer guardá-la na documentação do item. */
  readonly documentation?: string;
}

export interface StructureUse {
  readonly item: ItemDefinition;
  readonly imported: ImportedStructure;
}

/** O item com a estrutura do arquivo no lugar da dele. */
export function withImportedStructure({
  item,
  imported,
}: StructureUse): ItemDefinition {
  const { structure, collection, documentation } = imported;
  if (documentation === undefined) {
    return { ...item, structure, collection };
  }
  return {
    ...item,
    structure,
    collection,
    documentation: withDocumentation({
      documentation: item.documentation,
      text: documentation,
    }),
  };
}

export interface ItemImport {
  readonly graph: Graph;
  readonly declarations: Declarations;
  readonly imported: ImportedStructure;
}

/** Um item de dados novo, já com a estrutura do arquivo, no fim da lista. */
export function addImportedItem(params: ItemImport): Declarations {
  const { graph, declarations, imported } = params;
  const added = addItem({ graph, declarations });
  const newPosition = declarations.itemDefinitions.length;
  return {
    ...added,
    itemDefinitions: added.itemDefinitions.map((item, position) =>
      position === newPosition
        ? withImportedStructure({ item, imported })
        : item,
    ),
  };
}
