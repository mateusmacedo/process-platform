import type {
  DeclarationChanges,
  RevisionComparison,
} from '@/shared/api/process-contract';
import { toComparison } from '@/shared/api/process-contract-readers';

import { comparisonView, isUnchanged } from './comparison-view';
import { payloadOfText } from './document-payload';
import type { Graph, GraphNode } from './model/blocks';
import type { Collaboration } from './model/collaboration';
import { SHOP_COLLABORATION } from './model/collaboration-test-kit';
import { type Declarations, EMPTY_DECLARATIONS } from './model/declarations';
import { SUBSCRIBED_DECLARATIONS } from './model/declarations-test-kit';
import { DOCUMENT_VERSION } from './model/document';
import { serializeDocument } from './model/draft';
import type { LabeledEdge } from './model/editing';
import { block, link } from './model/test-graph';

function payloadOf(
  graph: Graph<GraphNode, LabeledEdge>,
  declarations?: Declarations,
) {
  const text = serializeDocument({
    version: DOCUMENT_VERSION,
    lanes: [],
    graph,
    declarations,
  });
  return payloadOfText(text);
}

const before = payloadOf({
  nodes: [
    block({ id: 'start', type: 'start' }),
    block({ id: 'review', type: 'task', data: { label: 'Revisar' } }),
    block({ id: 'old', type: 'task', data: { label: 'Etapa antiga' } }),
  ],
  edges: [link({ source: 'start', target: 'review' })],
});

const after = payloadOf({
  nodes: [
    block({ id: 'start', type: 'start' }),
    block({
      id: 'review',
      type: 'task',
      data: { label: 'Revisar o contrato' },
    }),
    block({ id: 'new', type: 'task', data: { label: 'Etapa nova' } }),
  ],
  edges: [
    {
      ...link({ source: 'review', target: 'new' }),
      data: { label: 'Aprovado' },
    },
  ],
});

const comparison: RevisionComparison = {
  from: '1',
  to: 'draft',
  nodes: {
    added: ['new'],
    removed: ['old'],
    changed: [{ id: 'review', fields: ['título'] }],
  },
  edges: {
    added: ['review-out-new'],
    removed: ['start-out-review'],
    changed: [],
  },
};

describe('comparisonView: ligação de dados', () => {
  it('diz quem lê e quem grava o objeto, em vez de uma conexão', () => {
    const documented = payloadOf({
      nodes: [
        block({ id: 'task', type: 'task', data: { label: 'Pagar' } }),
        block({ id: 'order', type: 'data-object', data: { label: 'Pedido' } }),
      ],
      edges: [
        link({ source: 'order', target: 'task' }),
        link({ source: 'task', target: 'order' }),
      ],
    });

    const view = comparisonView({
      comparison: {
        from: '1',
        to: 'draft',
        nodes: { added: [], removed: [], changed: [] },
        edges: {
          added: ['order-out-task', 'task-out-order'],
          removed: [],
          changed: [],
        },
      },
      from: before,
      to: documented,
    });

    expect(view.connections.map(({ description }) => description)).toEqual([
      'Dado Pedido, lido por Pagar',
      'Dado Pedido, gravado por Pagar',
    ]);
  });
});

describe('comparisonView', () => {
  it('dá nome e tipo aos blocos, lendo o removido do lado antigo e o resto do lado novo', () => {
    const view = comparisonView({ comparison, from: before, to: after });

    expect(view.blocks).toEqual([
      {
        nodeId: 'new',
        name: 'Etapa nova',
        kindLabel: 'Etapa',
        change: 'added',
        fields: [],
      },
      {
        nodeId: 'old',
        name: 'Etapa antiga',
        kindLabel: 'Etapa',
        change: 'removed',
        fields: [],
      },
      {
        nodeId: 'review',
        name: 'Revisar o contrato',
        kindLabel: 'Etapa',
        change: 'changed',
        fields: ['título'],
      },
    ]);
  });

  it('descreve cada conexão com os nomes das pontas e o rótulo, quando há', () => {
    const view = comparisonView({ comparison, from: before, to: after });

    expect(view.connections).toEqual([
      {
        edgeId: 'review-out-new',
        description: 'Conexão de Revisar o contrato para Etapa nova, Aprovado',
        change: 'added',
      },
      {
        edgeId: 'start-out-review',
        description: 'Conexão de start para Revisar o contrato',
        change: 'removed',
      },
    ]);
  });

  it('encontra o bloco que está dentro de um subprocesso', () => {
    const inner: Graph = {
      nodes: [block({ id: 'deep', type: 'task', data: { label: 'Dentro' } })],
      edges: [],
    };
    const nested = payloadOf({
      nodes: [
        block({ id: 'sub', type: 'subprocess', data: { process: inner } }),
      ],
      edges: [],
    });

    const view = comparisonView({
      comparison: {
        ...comparison,
        nodes: { added: ['deep'], removed: [], changed: [] },
        edges: { added: [], removed: [], changed: [] },
      },
      from: null,
      to: nested,
    });

    expect(view.blocks).toMatchObject([{ nodeId: 'deep', name: 'Dentro' }]);
  });

  it('cai para os ids quando não deu para ler os desenhos', () => {
    const view = comparisonView({ comparison, from: null, to: null });

    expect(view.blocks[0]).toMatchObject({
      nodeId: 'new',
      name: 'new',
      kindLabel: '',
    });
    expect(view.connections[0]?.description).toBe('Conexão review-out-new');
  });
});

describe('isUnchanged', () => {
  it('só é verdade quando nenhum bloco nem conexão mudou', () => {
    const empty: RevisionComparison = {
      from: '1',
      to: '2',
      nodes: { added: [], removed: [], changed: [] },
      edges: { added: [], removed: [], changed: [] },
    };

    expect(
      isUnchanged(comparisonView({ comparison: empty, from: null, to: null })),
    ).toBe(true);
    expect(
      isUnchanged(comparisonView({ comparison, from: null, to: null })),
    ).toBe(false);
  });
});

describe('comparação das definições', () => {
  const groups = {
    added: [{ declarationId: 'e-1', name: 'Recusado', kindLabel: 'Erro' }],
    removed: [{ declarationId: 'i-1' }],
    changed: [],
  };
  const response = {
    from: '1',
    to: '2',
    nodes: {},
    edges: {},
    declarations: groups,
  };

  it('lê as definições que mudaram, com o id no lugar do nome que falta', () => {
    const comparison = toComparison(response);

    expect(comparison?.declarations?.removed).toEqual([
      { declarationId: 'i-1', name: 'i-1', kindLabel: '' },
    ]);
    expect(
      toComparison({ ...response, declarations: null }),
    ).not.toHaveProperty('declarations');
  });

  it('recusa as definições fora do formato', () => {
    expect(toComparison({ ...response, declarations: 'x' })).toBeNull();
    expect(
      toComparison({ ...response, declarations: { added: [{}] } }),
    ).toBeNull();
    expect(
      toComparison({ ...response, declarations: { changed: ['x'] } }),
    ).toBeNull();
  });

  it('mostra cada uma com a mudança e conta na comparação', () => {
    const comparison = toComparison(response) as RevisionComparison;

    const view = comparisonView({ comparison, from: null, to: null });

    expect(view.declarations).toEqual([
      {
        declarationId: 'e-1',
        name: 'Recusado',
        kindLabel: 'Erro',
        change: 'added',
      },
      { declarationId: 'i-1', name: 'i-1', kindLabel: '', change: 'removed' },
    ]);
    expect(isUnchanged(view)).toBe(false);
  });

  it('mostra a mensagem que mudou com o nome do tipo que o serviço dá', () => {
    const message = {
      declarationId: 'm-1',
      name: 'pedido.recebido',
      kindLabel: 'Mensagem',
    };
    const declarations = { added: [], removed: [], changed: [message] };
    const comparison = toComparison({
      ...response,
      declarations,
    }) as RevisionComparison;

    const view = comparisonView({ comparison, from: null, to: null });

    expect(view.declarations).toEqual([{ ...message, change: 'changed' }]);
  });

  it('dá à assinatura de correlação, que o serviço chama pelo id, o nome da chave dela no lado que a tem', () => {
    const removed = {
      declarationId: 'a-pedido',
      name: 'a-pedido',
      kindLabel: 'Assinatura de correlação',
    };
    const unknown = { ...removed, declarationId: 'a-2', name: 'a-2' };
    const comparison = toComparison({
      ...response,
      declarations: { added: [], removed: [removed], changed: [unknown] },
    }) as RevisionComparison;
    const graph = { nodes: [], edges: [] };

    const view = comparisonView({
      comparison,
      from: payloadOf(graph, SUBSCRIBED_DECLARATIONS),
      to: payloadOf(graph, {
        ...SUBSCRIBED_DECLARATIONS,
        correlationSubscriptions: [],
      }),
    });

    expect(view.declarations).toEqual([
      { ...removed, name: 'Pedido', change: 'removed' },
      { ...unknown, change: 'changed' },
    ]);
  });

  it('mostra a propriedade e a chave de correlação que mudaram', () => {
    const property = {
      declarationId: 'p-1',
      name: 'Número do pedido',
      kindLabel: 'Propriedade de correlação',
    };
    const key = {
      declarationId: 'k-1',
      name: 'Pedido',
      kindLabel: 'Chave de correlação',
    };
    const comparison = toComparison({
      ...response,
      declarations: { added: [property], removed: [key], changed: [] },
    }) as RevisionComparison;

    const view = comparisonView({ comparison, from: null, to: null });

    expect(view.declarations).toEqual([
      { ...property, change: 'added' },
      { ...key, change: 'removed' },
    ]);
  });
});

describe('comparação da colaboração', () => {
  function payloadWith(collaboration: Collaboration | undefined) {
    const text = serializeDocument({
      version: DOCUMENT_VERSION,
      lanes: [],
      graph: { nodes: [], edges: [] },
      declarations: { ...EMPTY_DECLARATIONS, collaboration },
    });
    return payloadOfText(text);
  }

  const participantChange = {
    declarationId: 'p-fornecedor',
    name: 'Fornecedor',
    kindLabel: 'Participante',
  };
  const flowChange = {
    declarationId: 'mf-pedido',
    name: 'Pedido',
    kindLabel: 'Fluxo de mensagem',
  };
  const unchanged = { added: [], removed: [], changed: [] };

  function compared(declarations: DeclarationChanges): RevisionComparison {
    return {
      from: '1',
      to: '2',
      nodes: unchanged,
      edges: unchanged,
      declarations,
    };
  }

  it('mostra o participante e o fluxo que entraram, com quem o fluxo liga', () => {
    const view = comparisonView({
      comparison: compared({
        ...unchanged,
        added: [participantChange, flowChange],
      }),
      from: payloadWith(undefined),
      to: payloadWith(SHOP_COLLABORATION),
    });

    expect(view.declarations).toEqual([
      { ...participantChange, change: 'added' },
      {
        ...flowChange,
        name: 'Pedido, de Loja para Fornecedor',
        change: 'added',
      },
    ]);
  });

  it('lê do lado antigo o que saiu e do novo o que mudou, sem mostrar o id de quem não tem nome', () => {
    const [shop, supplier] = SHOP_COLLABORATION.participants;
    const unnamed = {
      ...SHOP_COLLABORATION,
      participants: [shop, { ...supplier, name: undefined }],
      messageFlows: [],
    };

    const view = comparisonView({
      comparison: compared({
        ...unchanged,
        removed: [flowChange],
        changed: [{ ...participantChange, name: 'p-fornecedor' }],
      }),
      from: payloadWith(SHOP_COLLABORATION),
      to: payloadWith(unnamed),
    });

    expect(view.declarations.map(({ name, change }) => [name, change])).toEqual(
      [
        ['Pedido, de Loja para Fornecedor', 'removed'],
        ['Participante sem nome', 'changed'],
      ],
    );
  });

  it('fica com o nome do serviço quando não deu para ler os documentos', () => {
    const view = comparisonView({
      comparison: compared({ ...unchanged, added: [flowChange] }),
      from: null,
      to: null,
    });

    expect(view.declarations[0].name).toBe('Pedido');
  });
});
