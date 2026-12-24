import type { Graph } from './blocks';
import {
  addError,
  addItem,
  addReusableDefinition,
  changeError,
  changeItem,
  changeReusableDefinition,
  declarationIds,
  definitionUsage,
  errorUsage,
  itemUsage,
  numberedName,
  removeError,
  removeItem,
  removeReusableDefinition,
  renameItem,
} from './declaration-edits';
import { EMPTY_DECLARATIONS } from './declarations';
import { SAMPLE_DECLARATIONS } from './declarations-test-kit';

const position = { x: 0, y: 0 };

const graph: Graph = {
  nodes: [
    {
      id: 'sub',
      type: 'subprocess',
      position,
      data: {
        label: 'Cobrança',
        process: {
          nodes: [
            {
              id: 'fim',
              type: 'end',
              position,
              data: {
                label: 'Falhou',
                eventDefinitions: [
                  { id: 'd-1', type: 'error', errorRef: 'e-pedido' },
                ],
              },
            },
          ],
          edges: [],
        },
      },
    },
    {
      id: 'borda',
      type: 'exception',
      position,
      data: { label: 'Recusa', eventDefinitionRefs: ['r-1'] },
    },
  ],
  edges: [],
};

const declarations = SAMPLE_DECLARATIONS;

describe('numberedName', () => {
  it('pula os nomes em uso', () => {
    const taken = new Set(['erro_1', 'erro_2']);

    expect(numberedName({ base: 'erro', taken })).toBe('erro_3');
  });
});

describe('usos das definições', () => {
  it('junta os ids das declaradas e das contidas nos blocos', () => {
    const ids = declarationIds({ graph, declarations });

    expect([...ids].sort()).toEqual([
      'd-1',
      'e-estoque',
      'e-pedido',
      'pedido_invalido',
      'r-1',
    ]);
  });

  it('diz onde o item, o erro e a definição são usados', () => {
    expect(itemUsage({ declarations, itemId: 'pedido_invalido' })).toEqual([
      'erro "Pedido inválido"',
    ]);
    expect(errorUsage({ graph, declarations, errorId: 'e-pedido' })).toEqual([
      'uma definição reutilizável',
      'bloco "Cobrança › Falhou"',
    ]);
    expect(definitionUsage({ graph, definitionId: 'r-1' })).toEqual([
      'bloco "Recusa"',
    ]);
    expect(errorUsage({ graph, declarations, errorId: 'e-estoque' })).toEqual(
      [],
    );
  });
});

describe('edição dos itens de dados', () => {
  it('cria o item com um id livre', () => {
    const next = addItem({ graph, declarations: EMPTY_DECLARATIONS });

    expect(next.itemDefinitions).toEqual([{ id: 'estrutura_1' }]);
  });

  it('altera, renomeia com os erros e remove', () => {
    const changed = changeItem({
      declarations,
      id: 'pedido_invalido',
      change: (item) => ({ ...item, collection: true }),
    });
    const renamed = renameItem({
      declarations,
      from: 'pedido_invalido',
      to: 'recusa',
    });

    expect(changed.itemDefinitions[0].collection).toBe(true);
    expect(renamed.itemDefinitions[0].id).toBe('recusa');
    expect(renamed.errors[0].structureRef).toBe('recusa');
    expect(renamed.errors[1].structureRef).toBeUndefined();
    expect(
      removeItem({ declarations, id: 'pedido_invalido' }).itemDefinitions,
    ).toEqual([]);
  });
});

describe('edição dos erros', () => {
  it('cria o erro com nome e código livres', () => {
    const first = addError({ declarations: EMPTY_DECLARATIONS, id: 'e-1' });
    const second = addError({
      declarations: {
        ...EMPTY_DECLARATIONS,
        errors: [...first.errors, { id: 'e-2', name: 'x' }],
      },
      id: 'e-3',
    });

    expect(first.errors).toEqual([
      { id: 'e-1', name: 'erro_1', errorCode: 'ERRO_1' },
    ]);
    expect(second.errors[2]).toEqual({
      id: 'e-3',
      name: 'erro_2',
      errorCode: 'ERRO_2',
    });
  });

  it('altera e remove o erro', () => {
    const changed = changeError({
      declarations,
      id: 'e-estoque',
      change: (error) => ({ ...error, name: 'Esgotado' }),
    });

    expect(changed.errors[1].name).toBe('Esgotado');
    expect(removeError({ declarations, id: 'e-estoque' }).errors).toHaveLength(
      1,
    );
  });
});

describe('edição das definições reutilizáveis', () => {
  it('cria, altera e remove', () => {
    const added = addReusableDefinition({ declarations, id: 'r-2' });
    const changed = changeReusableDefinition({
      declarations: added,
      id: 'r-2',
      change: (definition) => ({ ...definition, errorRef: 'e-estoque' }),
    });

    expect(added.eventDefinitions[1]).toEqual({ id: 'r-2', type: 'error' });
    expect(changed.eventDefinitions[1].errorRef).toBe('e-estoque');
    expect(
      removeReusableDefinition({ declarations: changed, id: 'r-2' })
        .eventDefinitions,
    ).toEqual(declarations.eventDefinitions);
  });
});
