import type { Graph } from './blocks';
import {
  linkableSteps,
  linkData,
  linkedSteps,
  removeEdge,
} from './data-link-edits';
import { DOCUMENTED_PURCHASE as graph } from './data-object-test-kit';
import { updateBlockData } from './editing';
import { sequentialIds } from './test-graph';

const createId = sequentialIds('link');

describe('linkedSteps', () => {
  it('lista quem lê e quem grava o objeto, com o nome e a ligação', () => {
    expect(linkedSteps({ graph, objectId: 'order', use: 'write' })).toEqual([
      { edgeId: 'start-out-order', nodeId: 'start', name: 'Início' },
      { edgeId: 'approve-approved-order', nodeId: 'approve', name: 'Aprovar' },
    ]);
    expect(
      linkedSteps({ graph, objectId: 'order', use: 'read' }).map(
        (step) => step.name,
      ),
    ).toEqual(['Conferir', 'Pagar']);
  });

  it('pula a ligação de um bloco que não existe mais', () => {
    const broken: Graph = {
      nodes: graph.nodes.filter((node) => node.id !== 'pay'),
      edges: graph.edges,
    };

    expect(
      linkedSteps({ graph: broken, objectId: 'receipts', use: 'write' }),
    ).toEqual([]);
  });
});

describe('linkableSteps', () => {
  it('oferece as etapas que podem ler ou gravar e ainda não foram ligadas', () => {
    const ids = (use: 'read' | 'write') =>
      linkableSteps({ graph, objectId: 'order', use }).map((node) => node.id);

    expect(ids('read')).toEqual(['approve', 'end']);
    expect(ids('write')).toEqual(['check', 'pay', 'late']);
  });
});

describe('linkData', () => {
  it('liga a etapa que grava pela primeira saída dela', () => {
    const linked = linkData({
      graph,
      objectId: 'order',
      stepId: 'check',
      use: 'write',
      createId,
    });

    expect(linked.edges.at(-1)).toEqual({
      id: 'link-1',
      source: 'check',
      target: 'order',
      sourceHandle: 'out',
      targetHandle: 'in',
    });
  });

  it('liga a etapa que lê pela saída do objeto', () => {
    const linked = linkData({
      graph,
      objectId: 'receipts',
      stepId: 'check',
      use: 'read',
      createId,
    });

    expect(linked.edges.at(-1)).toMatchObject({
      source: 'receipts',
      target: 'check',
    });
  });

  it.each([
    ['a etapa já ligada', 'order', 'pay', 'read'],
    ['o desvio', 'order', 'high', 'read'],
    ['a leitura no evento que só grava', 'order', 'start', 'read'],
    ['o que não é objeto de dados', 'check', 'pay', 'read'],
    ['o objeto que não existe', 'gone', 'pay', 'read'],
  ] as const)(
    'devolve o próprio desenho com %s',
    (_, objectId, stepId, use) => {
      expect(linkData({ graph, objectId, stepId, use, createId })).toBe(graph);
    },
  );
});

describe('removeEdge', () => {
  it('tira só a ligação pedida', () => {
    const removed = removeEdge({ graph, edgeId: 'start-out-order' });

    expect(removed.edges).toHaveLength(graph.edges.length - 1);
    expect(removed.nodes).toBe(graph.nodes);
    expect(removeEdge({ graph, edgeId: 'nenhuma' })).toBe(graph);
  });
});

describe('mudar os dados do objeto', () => {
  it('mantém as ligações de quem o lê', () => {
    const renamed = updateBlockData({
      graph,
      nodeId: 'order',
      patch: { label: 'Pedido de compra' },
    });

    expect(renamed.edges).toEqual(graph.edges);
  });
});
