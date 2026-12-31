import { autoLayout } from './auto-layout';
import type { Graph, GraphNode, LinkData } from './blocks';
import { LANE_WIDTH, type Lane, laneAtBlock } from './document';
import type { LabeledEdge } from './editing';
import { BLOCK_SIZE } from './geometry';
import { block, decisionBranches, link } from './test-graph';

function at(node: GraphNode, x: number, y: number): GraphNode {
  return { ...node, position: { x, y } };
}

function nodeOf(graph: Graph, id: string): GraphNode {
  const node = graph.nodes.find((candidate) => candidate.id === id);
  if (!node) {
    throw new Error(`bloco ${id} ausente`);
  }
  return node;
}

interface SizedParams {
  readonly node: GraphNode;
  readonly width: number;
}

function sized({ node, width }: SizedParams): GraphNode {
  const measured = { ...node, measured: { width, height: BLOCK_SIZE.height } };
  return measured;
}

/** Início, paralelo e duas tarefas lado a lado, a primeira com a largura pedida. */
function sideBySide(width?: number): Graph {
  const first = block({ id: 'a', type: 'task' });
  return {
    nodes: [
      block({ id: 'start', type: 'start' }),
      block({
        id: 'split',
        type: 'parallel-split',
        data: { branches: decisionBranches },
      }),
      width === undefined ? first : sized({ node: first, width }),
      block({ id: 'b', type: 'task' }),
    ],
    edges: [
      link({ source: 'start', target: 'split' }),
      link({ source: 'split', target: 'a', sourceHandle: 'yes' }),
      link({ source: 'split', target: 'b', sourceHandle: 'no' }),
    ],
  };
}

const lanes: Lane[] = [
  { id: 'sales', name: 'Vendas', width: LANE_WIDTH },
  { id: 'finance', name: 'Financeiro', width: LANE_WIDTH },
];

const graph: Graph = {
  nodes: [
    at(
      block({ id: 'start', type: 'start', data: { laneId: 'sales' } }),
      900,
      900,
    ),
    at(
      block({
        id: 'decision',
        type: 'decision',
        data: { laneId: 'sales', branches: decisionBranches },
      }),
      0,
      0,
    ),
    at(
      block({ id: 'pay', type: 'automated-task', data: { laneId: 'finance' } }),
      50,
      50,
    ),
    at(
      block({ id: 'again', type: 'task', data: { laneId: 'sales' } }),
      10,
      500,
    ),
    {
      ...at(block({ id: 'failure', type: 'exception' }), 16, 48),
      parentId: 'pay',
    },
    at(block({ id: 'note', type: 'annotation' }), 777, 777),
    at(block({ id: 'end', type: 'end' }), 300, 300),
  ],
  edges: [
    link({ source: 'start', target: 'decision' }),
    link({ source: 'decision', target: 'pay', sourceHandle: 'yes' }),
    link({ source: 'decision', target: 'again', sourceHandle: 'no' }),
    link({ source: 'again', target: 'decision' }),
    link({ source: 'pay', target: 'end' }),
    link({ source: 'failure', target: 'end' }),
  ],
};

describe('autoLayout', () => {
  const result = autoLayout({ graph, lanes });

  it('põe cada bloco numa camada abaixo dos antecessores, ignorando os retornos', () => {
    const startY = nodeOf(result.graph, 'start').position.y;
    const decisionY = nodeOf(result.graph, 'decision').position.y;
    const payY = nodeOf(result.graph, 'pay').position.y;
    const endY = nodeOf(result.graph, 'end').position.y;

    expect(decisionY).toBeGreaterThan(startY);
    expect(payY).toBeGreaterThan(decisionY);
    expect(endY).toBeGreaterThan(payY);
    expect(nodeOf(result.graph, 'again').position.y).toBe(payY);
  });

  it('mantém cada bloco na coluna da própria raia e a ordem das raias', () => {
    for (const id of ['start', 'decision', 'again']) {
      const { x } = nodeOf(result.graph, id).position;
      expect(laneAtBlock({ lanes: result.lanes, x })?.id).toBe('sales');
    }
    expect(
      laneAtBlock({
        lanes: result.lanes,
        x: nodeOf(result.graph, 'pay').position.x,
      })?.id,
    ).toBe('finance');
    expect(result.lanes.map((lane) => lane.id)).toEqual(['sales', 'finance']);
  });

  it('deixa o bloco sem raia numa coluna depois das raias', () => {
    const right = result.lanes.reduce((sum, lane) => sum + lane.width, 0);

    expect(nodeOf(result.graph, 'end').position.x).toBeGreaterThanOrEqual(
      right,
    );
  });

  it('não move exceções presas nem anotações e preserva as conexões', () => {
    expect(nodeOf(result.graph, 'failure').position).toEqual({ x: 16, y: 48 });
    expect(nodeOf(result.graph, 'note').position).toEqual({ x: 777, y: 777 });
    expect(result.graph.edges).toBe(graph.edges);
  });

  it('não sobrepõe blocos na mesma camada', () => {
    const flat: Graph = {
      nodes: [
        block({ id: 'start', type: 'start' }),
        block({
          id: 'split',
          type: 'parallel-split',
          data: { branches: decisionBranches },
        }),
        block({ id: 'a', type: 'task' }),
        block({ id: 'b', type: 'task' }),
      ],
      edges: [
        link({ source: 'start', target: 'split' }),
        link({ source: 'split', target: 'a', sourceHandle: 'yes' }),
        link({ source: 'split', target: 'b', sourceHandle: 'no' }),
      ],
    };

    const laidOut = autoLayout({ graph: flat, lanes: [] }).graph;
    const a = nodeOf(laidOut, 'a').position;
    const b = nodeOf(laidOut, 'b').position;

    expect(a.y).toBe(b.y);
    expect(Math.abs(a.x - b.x)).toBeGreaterThanOrEqual(BLOCK_SIZE.width);
  });

  it('tira do eixo da decisão o bloco que uma ligação longa pula', () => {
    const skipping: Graph = {
      nodes: [
        block({ id: 'split', type: 'decision' }),
        block({ id: 'sign-off', type: 'task' }),
        block({ id: 'buy', type: 'task' }),
      ],
      edges: [
        link({ source: 'split', target: 'sign-off', sourceHandle: 'yes' }),
        link({ source: 'split', target: 'buy', sourceHandle: 'no' }),
        link({ source: 'sign-off', target: 'buy' }),
      ],
    };

    const laidOut = autoLayout({ graph: skipping, lanes: [] }).graph;
    const axis = nodeOf(laidOut, 'split').position.x + BLOCK_SIZE.width / 2;
    const skipped = nodeOf(laidOut, 'sign-off').position.x;

    expect(skipped + BLOCK_SIZE.width).toBeLessThanOrEqual(axis);
    expect(laidOut.nodes).toHaveLength(3);
  });

  it('põe os destinos dos dois pareceres da Aprovação lado a lado, abaixo dela', () => {
    const review: Graph = {
      nodes: [
        block({ id: 'start', type: 'start' }),
        block({ id: 'sign-off', type: 'approval' }),
        block({ id: 'done', type: 'end' }),
        block({ id: 'refused', type: 'end' }),
      ],
      edges: [
        link({ source: 'start', target: 'sign-off' }),
        link({ source: 'sign-off', target: 'done', sourceHandle: 'approved' }),
        link({
          source: 'sign-off',
          target: 'refused',
          sourceHandle: 'rejected',
        }),
      ],
    };

    const laidOut = autoLayout({ graph: review, lanes: [] }).graph;
    const approval = nodeOf(laidOut, 'sign-off').position;
    const done = nodeOf(laidOut, 'done').position;
    const refused = nodeOf(laidOut, 'refused').position;

    expect(done.y).toBeGreaterThan(approval.y);
    expect(refused.y).toBe(done.y);
    expect(Math.abs(done.x - refused.x)).toBeGreaterThanOrEqual(
      BLOCK_SIZE.width,
    );
  });

  it('mantém o vão entre as colunas quando um bloco é mais largo que o padrão', () => {
    const laidOut = autoLayout({ graph: sideBySide(240), lanes: [] }).graph;

    const gap =
      nodeOf(laidOut, 'b').position.x - (nodeOf(laidOut, 'a').position.x + 240);

    expect(gap).toBeGreaterThanOrEqual(32);
  });

  it('põe os blocos sem medida como os de largura padrão', () => {
    const unmeasured = autoLayout({ graph: sideBySide(), lanes: [] }).graph;
    const standard = autoLayout({
      graph: sideBySide(BLOCK_SIZE.width),
      lanes: [],
    }).graph;

    expect(unmeasured.nodes.map((node) => node.position)).toEqual(
      standard.nodes.map((node) => node.position),
    );
    expect(unmeasured.nodes.map((node) => node.position.x)).toEqual([
      160, 160, 48, 272,
    ]);
  });

  it('alarga a raia para caber as colunas medidas', () => {
    const graph = sideBySide(240);
    const inSales: Graph = {
      nodes: graph.nodes.map((node) => ({
        ...node,
        data: { ...node.data, laneId: 'sales' },
      })),
      edges: graph.edges,
    };

    const arranged = autoLayout({ graph: inSales, lanes });

    expect(arranged.lanes[0]?.width).toBe(560);
  });
});

describe('autoLayout com conexões presas na borda', () => {
  it('move os blocos e mantém onde cada ponta foi presa', () => {
    const data: LinkData = {
      label: 'Segue',
      anchors: {
        source: { side: 'right', at: 0.5 },
        target: { side: 'left', at: 0.25 },
      },
    };
    const anchored: Graph<GraphNode, LabeledEdge> = {
      nodes: [
        at(block({ id: 'start', type: 'start' }), 0, 0),
        at(block({ id: 'task', type: 'task' }), 700, 0),
      ],
      edges: [{ ...link({ source: 'start', target: 'task' }), data }],
    };

    const arranged = autoLayout({ graph: anchored, lanes: [] }).graph;

    expect(nodeOf(arranged, 'task').position).not.toEqual({ x: 700, y: 0 });
    expect(arranged.edges[0]?.data).toEqual(data);
  });
});
