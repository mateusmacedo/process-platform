import type { Graph } from './blocks';
import { SHOP_COLLABORATION } from './collaboration-test-kit';
import {
  addDeclaration,
  addItem,
  addReusableDefinition,
  changeDeclaration,
  changeItem,
  changeReusableDefinition,
  declarationIds,
  declarationUsage,
  definitionUsage,
  itemUsage,
  numberedName,
  removeDeclaration,
  removeItem,
  removeReusableDefinition,
  renameItem,
  renameItemRefs,
} from './declaration-edits';
import { EMPTY_DECLARATIONS, type EventDefinitionType } from './declarations';
import {
  EVENT_DECLARATIONS,
  SAMPLE_DECLARATIONS,
} from './declarations-test-kit';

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

  it('junta os ids da colaboração, dos participantes e dos fluxos de mensagem', () => {
    const ids = declarationIds({
      graph: { nodes: [], edges: [] },
      declarations: {
        ...EMPTY_DECLARATIONS,
        collaboration: SHOP_COLLABORATION,
      },
    });

    expect(ids).toEqual(
      new Set(['col-compra', 'p-loja', 'p-fornecedor', 'mf-pedido']),
    );
  });

  it('diz onde o item, o erro e a definição são usados', () => {
    expect(
      itemUsage({ graph, declarations, itemId: 'pedido_invalido' }),
    ).toEqual(['erro "Pedido inválido"']);
    expect(
      declarationUsage({
        graph,
        declarations,
        type: 'error',
        id: 'e-pedido',
      }),
    ).toEqual(['uma definição reutilizável', 'bloco "Cobrança › Falhou"']);
    expect(definitionUsage({ graph, definitionId: 'r-1' })).toEqual([
      'bloco "Recusa"',
    ]);
    expect(
      declarationUsage({
        graph,
        declarations,
        type: 'error',
        id: 'e-estoque',
      }),
    ).toEqual([]);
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

describe('o item de dados nos objetos do desenho', () => {
  const object = (id: string, label: string) => ({
    id,
    type: 'data-object',
    position,
    data: { label, itemRef: 'pedido_invalido' },
  });
  const documented: Graph = {
    nodes: [
      object('o-1', 'Pedido'),
      { id: 'fim', type: 'end', position, data: { label: 'Fim' } },
      {
        id: 'sub',
        type: 'subprocess',
        position,
        data: {
          label: 'Cobrança',
          process: { nodes: [object('o-2', 'Recusa')], edges: [] },
        },
      },
    ],
    edges: [],
  };

  it('conta como uso o objeto que o representa, em qualquer nível', () => {
    expect(
      itemUsage({
        graph: documented,
        declarations: EMPTY_DECLARATIONS,
        itemId: 'pedido_invalido',
      }),
    ).toEqual([
      'objeto de dados "Pedido"',
      'objeto de dados "Cobrança › Recusa"',
    ]);
  });

  it('leva o id novo aos objetos, inclusive nos subprocessos', () => {
    const renamed = renameItemRefs({
      graph: documented,
      from: 'pedido_invalido',
      to: 'pedido',
    });

    expect(renamed.nodes[0].data.itemRef).toBe('pedido');
    expect(renamed.nodes[1]).toBe(documented.nodes[1]);
    expect(renamed.nodes[2].data.process?.nodes[0].data.itemRef).toBe('pedido');
  });
});

describe('edição das declarações de evento', () => {
  it.each([
    ['error', 'errors', 'errorCode', 'erro', 'ERRO'],
    ['escalation', 'escalations', 'escalationCode', 'escalacao', 'ESCALACAO'],
  ] as const)(
    'cria com nome e código livres (%s)',
    (type, listKey, codeMember, name, code) => {
      const first = addDeclaration({
        declarations: EMPTY_DECLARATIONS,
        type,
        id: 'e-1',
      });
      const second = addDeclaration({ declarations: first, type, id: 'e-2' });

      expect(second[listKey]).toEqual([
        { id: 'e-1', name: `${name}_1`, [codeMember]: `${code}_1` },
        { id: 'e-2', name: `${name}_2`, [codeMember]: `${code}_2` },
      ]);
    },
  );

  it('cria o sinal só com o nome', () => {
    const next = addDeclaration({
      declarations: EMPTY_DECLARATIONS,
      type: 'signal',
      id: 's-1',
    });

    expect(next.signals).toEqual([{ id: 's-1', name: 'sinal_1' }]);
  });

  it('cria a mensagem só com o nome', () => {
    const next = addDeclaration({
      declarations: EMPTY_DECLARATIONS,
      type: 'message',
      id: 'm-1',
    });

    expect(next.messages).toEqual([{ id: 'm-1', name: 'mensagem_1' }]);
  });

  it('altera e remove', () => {
    const changed = changeDeclaration({
      declarations,
      type: 'error',
      id: 'e-estoque',
      change: (error) => ({ ...error, name: 'Esgotado' }),
    });
    const removed = removeDeclaration({
      declarations,
      type: 'error',
      id: 'e-estoque',
    });

    expect(changed.errors[1].name).toBe('Esgotado');
    expect(removed.errors).toHaveLength(1);
  });

  it.each<[EventDefinitionType, string]>([
    ['escalation', 'x-atraso'],
    ['signal', 's-pago'],
    ['message', 'm-pedido'],
  ])(
    'diz onde a declaração é usada e onde o item dela é usado (%s)',
    (type, id) => {
      const usage = declarationUsage({
        graph,
        declarations: EVENT_DECLARATIONS,
        type,
        id,
      });

      expect(usage).toEqual(['uma definição reutilizável']);
    },
  );

  it.each(['send-message', 'receive-task'])(
    'diz que a mensagem é usada pela tarefa (%s)',
    (type) => {
      const data = { label: 'Pedido', messageRef: 'm-pedido' };
      const usage = declarationUsage({
        graph: { nodes: [{ id: 't', type, position, data }], edges: [] },
        declarations: { ...EVENT_DECLARATIONS, eventDefinitions: [] },
        type: 'message',
        id: 'm-pedido',
      });

      expect(usage).toEqual(['bloco "Pedido"']);
    },
  );

  it('cita escalação, sinal e mensagem no uso do item e acompanha o novo nome', () => {
    const renamed = renameItem({
      declarations: EVENT_DECLARATIONS,
      from: 'pedido_invalido',
      to: 'recusa',
    });

    expect(
      itemUsage({
        graph,
        declarations: EVENT_DECLARATIONS,
        itemId: 'pedido_invalido',
      }),
    ).toEqual([
      'erro "Pedido inválido"',
      'escalação "Atraso"',
      'sinal "pedido-pago"',
      'mensagem "pedido.recebido"',
    ]);
    expect(renamed.escalations[0].structureRef).toBe('recusa');
    expect(renamed.signals[0].structureRef).toBe('recusa');
    expect(renamed.messages[0]).toEqual({
      id: 'm-pedido',
      name: 'pedido.recebido',
      itemRef: 'recusa',
    });
  });
});

describe('edição das definições reutilizáveis', () => {
  it('cria, altera e remove', () => {
    const added = addReusableDefinition({
      declarations,
      type: 'error',
      id: 'r-2',
    });
    const changed = changeReusableDefinition({
      declarations: added,
      id: 'r-2',
      change: (definition) => ({ ...definition, errorRef: 'e-estoque' }),
    });

    expect(added.eventDefinitions[1]).toEqual({ id: 'r-2', type: 'error' });
    expect(changed.eventDefinitions[1]).toMatchObject({
      errorRef: 'e-estoque',
    });
    expect(
      removeReusableDefinition({ declarations: changed, id: 'r-2' })
        .eventDefinitions,
    ).toEqual(declarations.eventDefinitions);
  });
});
