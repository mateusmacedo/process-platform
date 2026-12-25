import {
  anchoredConnection,
  linkDataWithAnchor,
  updateEdgeAnchor,
} from './anchored-edges';
import type { Graph, GraphNode } from './blocks';
import type { LabeledEdge } from './editing';
import { block, link } from './test-graph';

const RIGHT_MIDDLE = { side: 'right', at: 0.5 } as const;
const LEFT_QUARTER = { side: 'left', at: 0.25 } as const;

describe('linkDataWithAnchor', () => {
  it('prende a ponta sem perder o nome da conexão', () => {
    expect(
      linkDataWithAnchor({
        data: { label: 'Aprovado' },
        end: 'source',
        anchor: RIGHT_MIDDLE,
      }),
    ).toStrictEqual({ label: 'Aprovado', anchors: { source: RIGHT_MIDDLE } });
  });

  it('solta a última ponta presa e deixa só o nome', () => {
    expect(
      linkDataWithAnchor({
        data: { label: 'Aprovado', anchors: { source: RIGHT_MIDDLE } },
        end: 'source',
        anchor: undefined,
      }),
    ).toStrictEqual({ label: 'Aprovado' });
  });

  it('não deixa dado nenhum na conexão sem nome e sem ponta presa', () => {
    expect(
      linkDataWithAnchor({
        data: { anchors: { target: LEFT_QUARTER } },
        end: 'target',
        anchor: undefined,
      }),
    ).toBeUndefined();
  });
});

describe('anchoredConnection', () => {
  const connection = { source: 'a', target: 'b', sourceHandle: 'out' };

  it('leva o lugar da ponta solta junto da ligação', () => {
    expect(
      anchoredConnection({ connection, end: 'target', anchor: LEFT_QUARTER }),
    ).toStrictEqual({
      ...connection,
      data: { anchors: { target: LEFT_QUARTER } },
    });
  });

  it('mantém o nome e a ponta que não foi movida', () => {
    const moved = anchoredConnection({
      connection,
      data: { label: 'Volta', anchors: { source: RIGHT_MIDDLE } },
      end: 'target',
      anchor: LEFT_QUARTER,
    });

    expect(moved.data).toStrictEqual({
      label: 'Volta',
      anchors: { source: RIGHT_MIDDLE, target: LEFT_QUARTER },
    });
  });
});

describe('updateEdgeAnchor', () => {
  const graph: Graph<GraphNode, LabeledEdge> = {
    nodes: [
      block({ id: 'a', type: 'task' }),
      block({ id: 'b', type: 'task' }),
      block({ id: 'c', type: 'task' }),
    ],
    edges: [
      { ...link({ source: 'a', target: 'b' }), data: { label: 'Segue' } },
      link({ source: 'b', target: 'c' }),
    ],
  };

  it('prende a ponta só da conexão indicada', () => {
    const changed = updateEdgeAnchor({
      graph,
      edgeId: 'a-out-b',
      end: 'target',
      anchor: LEFT_QUARTER,
    });

    expect(changed.edges[0]?.data).toStrictEqual({
      label: 'Segue',
      anchors: { target: LEFT_QUARTER },
    });
    expect(changed.edges[1]).toBe(graph.edges[1]);
    expect(changed.nodes).toBe(graph.nodes);
  });

  it('devolve a ponta ao ponto de ligação do bloco', () => {
    const anchored = updateEdgeAnchor({
      graph,
      edgeId: 'b-out-c',
      end: 'source',
      anchor: RIGHT_MIDDLE,
    });

    const released = updateEdgeAnchor({
      graph: anchored,
      edgeId: 'b-out-c',
      end: 'source',
      anchor: undefined,
    });

    expect(released.edges[1]?.data).toBeUndefined();
  });

  it('devolve o próprio grafo quando a conexão não existe', () => {
    expect(
      updateEdgeAnchor({
        graph,
        edgeId: 'x',
        end: 'source',
        anchor: RIGHT_MIDDLE,
      }),
    ).toBe(graph);
  });
});
