import {
  EMPTY_DECLARATIONS,
  type ItemDefinition,
  type ItemStructure,
} from '../model/declarations';
import { PURCHASE_ITEM } from '../model/item-structure-test-kit';
import { addImportedItem, withImportedStructure } from './imported-structure';

const STRUCTURE: ItemStructure = {
  type: 'object',
  properties: { total: { type: 'number' } },
};

describe('withImportedStructure', () => {
  it('troca a estrutura inteira e a coleção, e mantém o resto do item', () => {
    const item: ItemDefinition = {
      ...PURCHASE_ITEM,
      kind: 'physical',
      documentation: [{ text: 'Do item' }],
    };

    expect(
      withImportedStructure({
        item,
        imported: { structure: STRUCTURE, collection: true },
      }),
    ).toEqual({
      id: 'pedido',
      kind: 'physical',
      documentation: [{ text: 'Do item' }],
      collection: true,
      structure: STRUCTURE,
    });
  });

  it('guarda a descrição aceita no lugar do primeiro texto da documentação', () => {
    const item: ItemDefinition = {
      id: 'pedido',
      documentation: [{ text: 'Antes' }, { text: 'Outro' }],
    };

    expect(
      withImportedStructure({
        item,
        imported: {
          structure: STRUCTURE,
          collection: false,
          documentation: 'Pedido de compra',
        },
      }).documentation,
    ).toEqual([{ text: 'Pedido de compra' }, { text: 'Outro' }]);
  });
});

describe('addImportedItem', () => {
  it('cria o item no fim da lista, já com a estrutura, sem tocar nos outros', () => {
    const declarations = addImportedItem({
      graph: { nodes: [], edges: [] },
      declarations: { ...EMPTY_DECLARATIONS, itemDefinitions: [PURCHASE_ITEM] },
      imported: { structure: STRUCTURE, collection: false },
    });

    expect(declarations.itemDefinitions).toEqual([
      PURCHASE_ITEM,
      { id: 'estrutura_1', collection: false, structure: STRUCTURE },
    ]);
  });
});
