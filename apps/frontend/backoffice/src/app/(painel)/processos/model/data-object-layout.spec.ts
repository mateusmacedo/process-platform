import { autoLayout } from './auto-layout';
import type { Graph, GraphNode } from './blocks';
import { followingObjects } from './data-object-layout';
import { block, link } from './test-graph';

function at(node: GraphNode, x: number, y: number): GraphNode {
  return { ...node, position: { x, y } };
}

const graph: Graph = {
  nodes: [
    at(block({ id: 'start', type: 'start' }), 400, 0),
    at(block({ id: 'pay', type: 'task' }), 700, 500),
    {
      ...at(block({ id: 'late', type: 'exception' }), 16, 48),
      parentId: 'pay',
    },
    at(block({ id: 'order', type: 'data-object' }), 950, 520),
    at(block({ id: 'log', type: 'data-object' }), 900, 700),
    at(block({ id: 'loose', type: 'data-object' }), 33, 44),
  ],
  edges: [
    link({ source: 'start', target: 'pay' }),
    link({ source: 'order', target: 'pay' }),
    link({ source: 'start', target: 'order' }),
    link({ source: 'late', target: 'log' }),
  ],
};

describe('followingObjects', () => {
  it('leva o objeto junto da primeira etapa a que está ligado', () => {
    const followed = followingObjects({
      graph,
      positions: new Map([
        ['start', { x: 0, y: 0 }],
        ['pay', { x: 100, y: 200 }],
      ]),
    });

    expect(followed.get('order')).toEqual({ x: 350, y: 220 });
  });

  it('segue a etapa dona quando a ligação sai de uma exceção', () => {
    const followed = followingObjects({
      graph,
      positions: new Map([['pay', { x: 100, y: 200 }]]),
    });

    expect(followed.get('log')).toEqual({ x: 300, y: 400 });
  });

  it('deixa parado o objeto sem ligação e o da etapa que não mudou', () => {
    const followed = followingObjects({ graph, positions: new Map() });

    expect(followed.size).toBe(0);
  });
});

describe('autoLayout com objetos de dados', () => {
  it('mantém a distância entre o objeto e a etapa', () => {
    const { graph: laidOut } = autoLayout({ graph, lanes: [] });
    const of = (id: string) =>
      laidOut.nodes.find((node) => node.id === id)?.position ?? { x: 0, y: 0 };

    expect({
      x: of('order').x - of('pay').x,
      y: of('order').y - of('pay').y,
    }).toEqual({ x: 250, y: 20 });
    expect(of('loose')).toEqual({ x: 33, y: 44 });
  });
});
