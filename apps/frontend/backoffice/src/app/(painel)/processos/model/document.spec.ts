import type { GraphNode } from './blocks';
import {
  addLane,
  assignLane,
  growLanesToFit,
  LANE_WIDTH,
  type Lane,
  laneAtBlock,
  laneBands,
  laneIssues,
  MAX_LANE_WIDTH,
  moveLane,
  type ProcessDocument,
  renameLane,
  resizeLane,
  syncLanesFromPosition,
} from './document';
import { block } from './test-graph';

const lanes: Lane[] = [
  { id: 'sales', name: 'Vendas', width: LANE_WIDTH },
  { id: 'finance', name: 'Financeiro', width: LANE_WIDTH },
];

function at(node: GraphNode, x: number): GraphNode {
  return { ...node, position: { x, y: 100 } };
}

const document: ProcessDocument = {
  version: 2,
  lanes,
  graph: {
    nodes: [
      at(
        block({
          id: 'review',
          type: 'human-task',
          data: { laneId: 'sales', role: 'Vendas' },
        }),
        64,
      ),
      at(
        block({
          id: 'charge',
          type: 'automated-task',
          data: { laneId: 'finance' },
        }),
        320,
      ),
      at(block({ id: 'free', type: 'task' }), 800),
    ],
    edges: [],
  },
};

function nodeOf(source: ProcessDocument, id: string): GraphNode | undefined {
  return source.graph.nodes.find((node) => node.id === id);
}

describe('geometria das raias', () => {
  it('põe as raias lado a lado na ordem da lista', () => {
    expect(laneBands(lanes).map((band) => band.left)).toEqual([0, LANE_WIDTH]);
  });

  it('acha a raia pelo centro do bloco', () => {
    expect(laneAtBlock({ lanes, x: 64 })?.id).toBe('sales');
    expect(laneAtBlock({ lanes, x: 320 })?.id).toBe('finance');
    expect(laneAtBlock({ lanes, x: 800 })).toBeUndefined();
  });
});

describe('addLane', () => {
  it('cria a raia no fim com nome provisório', () => {
    const result = addLane({ document, createId: () => 'ops' });

    expect(result.lanes.at(-1)).toEqual({
      id: 'ops',
      name: 'Raia 3',
      width: LANE_WIDTH,
    });
  });
});

describe('renameLane', () => {
  it('renomeia e atualiza o papel das tarefas humanas da raia', () => {
    const result = renameLane({ document, laneId: 'sales', name: 'Comercial' });

    expect(result.lanes[0]?.name).toBe('Comercial');
    expect(nodeOf(result, 'review')?.data.role).toBe('Comercial');
  });

  it('ignora raia que não existe', () => {
    expect(renameLane({ document, laneId: 'x', name: 'Y' })).toBe(document);
  });
});

describe('moveLane', () => {
  it('troca a raia com a vizinha e leva os blocos junto', () => {
    const result = moveLane({
      document,
      laneId: 'finance',
      direction: 'before',
    });

    expect(result.lanes.map((lane) => lane.id)).toEqual(['finance', 'sales']);
    expect(nodeOf(result, 'charge')?.position.x).toBe(320 - LANE_WIDTH);
    expect(nodeOf(result, 'review')?.position.x).toBe(64 + LANE_WIDTH);
    expect(nodeOf(result, 'free')?.position.x).toBe(800);
  });

  it('não move além das pontas', () => {
    expect(moveLane({ document, laneId: 'sales', direction: 'before' })).toBe(
      document,
    );
  });
});

describe('assignLane', () => {
  it('leva a tarefa humana para a raia e troca o responsável', () => {
    const result = assignLane({
      document,
      nodeId: 'review',
      laneId: 'finance',
    });
    const review = nodeOf(result, 'review');

    expect(review?.data).toMatchObject({
      laneId: 'finance',
      role: 'Financeiro',
    });
    expect(laneAtBlock({ lanes, x: review?.position.x ?? 0 })?.id).toBe(
      'finance',
    );
  });
});

describe('papel da raia na Aprovação', () => {
  const withApproval: ProcessDocument = {
    ...document,
    graph: {
      ...document.graph,
      nodes: [
        ...document.graph.nodes,
        at(
          block({ id: 'ok', type: 'approval', data: { laneId: 'sales' } }),
          64,
        ),
      ],
    },
  };

  it('dá o papel da raia à Aprovação que entra nela, e não ao bloco sem papel', () => {
    const result = assignLane({
      document: withApproval,
      nodeId: 'ok',
      laneId: 'finance',
    });
    const charge = assignLane({
      document: withApproval,
      nodeId: 'charge',
      laneId: 'sales',
    });

    expect(nodeOf(result, 'ok')?.data).toMatchObject({
      laneId: 'finance',
      role: 'Financeiro',
    });
    expect(nodeOf(charge, 'charge')?.data.role).toBeUndefined();
  });

  it('atualiza o papel aprovador quando a raia muda de nome', () => {
    const result = renameLane({
      document: withApproval,
      laneId: 'sales',
      name: 'Comercial',
    });

    expect(nodeOf(result, 'ok')?.data.role).toBe('Comercial');
  });
});

describe('syncLanesFromPosition', () => {
  it('atualiza a raia dos blocos movidos pela posição em que caíram', () => {
    const moved: ProcessDocument = {
      ...document,
      graph: {
        ...document.graph,
        nodes: document.graph.nodes.map((node) =>
          node.id === 'review' ? at(node, 320) : node,
        ),
      },
    };

    const result = syncLanesFromPosition({
      document: moved,
      nodeIds: ['review'],
    });

    expect(nodeOf(result, 'review')?.data).toMatchObject({
      laneId: 'finance',
      role: 'Financeiro',
    });
  });

  it('tira a raia do bloco que saiu de todas as colunas', () => {
    const result = syncLanesFromPosition({
      document: {
        ...document,
        graph: {
          ...document.graph,
          nodes: document.graph.nodes.map((node) =>
            node.id === 'charge' ? at(node, 900) : node,
          ),
        },
      },
      nodeIds: ['charge'],
    });

    expect(nodeOf(result, 'charge')?.data.laneId).toBeUndefined();
  });

  it('devolve o mesmo documento quando nada muda', () => {
    expect(syncLanesFromPosition({ document, nodeIds: ['review'] })).toBe(
      document,
    );
  });
});

/** Vendas ocupa de 0 a 256 e Financeiro de 256 a 512; cada bloco cabe com folga na raia dele. */
const roomy: ProcessDocument = {
  version: 2,
  lanes,
  graph: {
    nodes: [
      at(block({ id: 'sell', type: 'task', data: { laneId: 'sales' } }), 32),
      at(block({ id: 'bill', type: 'task', data: { laneId: 'finance' } }), 288),
      {
        ...block({ id: 'late', type: 'exception' }),
        parentId: 'bill',
        position: { x: 150, y: -10 },
      },
      at(block({ id: 'loose', type: 'task' }), 800),
    ],
    edges: [],
  },
};

function widths(source: ProcessDocument): number[] {
  return source.lanes.map((lane) => lane.width);
}

function xOf(source: ProcessDocument, id: string): number | undefined {
  return nodeOf(source, id)?.position.x;
}

interface DroppedParams {
  readonly id: string;
  readonly x: number;
}

/** O documento com o bloco solto na posição `x`, como fica no fim de um arraste. */
function dropped({ id, x }: DroppedParams): ProcessDocument {
  const nodes = roomy.graph.nodes.map((node) =>
    node.id === id ? at(node, x) : node,
  );
  return { ...roomy, graph: { ...roomy.graph, nodes } };
}

describe('resizeLane', () => {
  it('alarga a raia e leva junto as colunas à direita com os blocos delas', () => {
    const result = resizeLane({ document: roomy, laneId: 'sales', width: 320 });

    expect(widths(result)).toEqual([320, LANE_WIDTH]);
    expect(xOf(result, 'sell')).toBe(32);
    expect(xOf(result, 'bill')).toBe(352);
    expect(xOf(result, 'loose')).toBe(864);
  });

  it('não mexe no evento preso a um bloco, que acompanha o dono', () => {
    const result = resizeLane({ document: roomy, laneId: 'sales', width: 320 });

    expect(nodeOf(result, 'late')?.position).toEqual({ x: 150, y: -10 });
  });

  it('estreita só até o que os blocos da raia ocupam, com a folga', () => {
    const result = resizeLane({ document: roomy, laneId: 'sales', width: 100 });

    expect(widths(result)).toEqual([240, LANE_WIDTH]);
    expect(xOf(result, 'bill')).toBe(272);
  });

  it('ajusta a largura pedida à grade e ao teto', () => {
    const snapped = resizeLane({
      document: roomy,
      laneId: 'finance',
      width: 301,
    });
    const capped = resizeLane({
      document: roomy,
      laneId: 'finance',
      width: 99999,
    });

    expect(widths(snapped)).toEqual([LANE_WIDTH, 304]);
    expect(widths(capped)).toEqual([LANE_WIDTH, MAX_LANE_WIDTH]);
  });

  it('devolve o mesmo documento quando a largura não muda ou a raia não existe', () => {
    expect(
      resizeLane({ document: roomy, laneId: 'sales', width: LANE_WIDTH }),
    ).toBe(roomy);
    expect(resizeLane({ document: roomy, laneId: 'x', width: 400 })).toBe(
      roomy,
    );
  });
});

describe('growLanesToFit', () => {
  it('cresce para a direita quando o bloco passa da borda sem mudar de raia', () => {
    const result = growLanesToFit({
      document: dropped({ id: 'sell', x: 120 }),
      nodeIds: ['sell'],
    });

    expect(widths(result)).toEqual([320, LANE_WIDTH]);
    expect(xOf(result, 'sell')).toBe(120);
    expect(xOf(result, 'bill')).toBe(352);
  });

  it('cresce para a esquerda empurrando o conteúdo da própria raia', () => {
    const result = growLanesToFit({
      document: dropped({ id: 'bill', x: 200 }),
      nodeIds: ['bill'],
    });

    expect(widths(result)).toEqual([LANE_WIDTH, 336]);
    expect(xOf(result, 'sell')).toBe(32);
    expect(xOf(result, 'bill')).toBe(280);
    expect(xOf(result, 'loose')).toBe(880);
  });

  it('não muda nada com o bloco dentro da raia, fora de todas ou preso a outro', () => {
    expect(growLanesToFit({ document: roomy, nodeIds: ['sell'] })).toBe(roomy);
    expect(growLanesToFit({ document: roomy, nodeIds: ['loose'] })).toBe(roomy);
    expect(growLanesToFit({ document: roomy, nodeIds: ['late'] })).toBe(roomy);
    expect(growLanesToFit({ document: roomy, nodeIds: ['x'] })).toBe(roomy);
  });
});

describe('laneIssues', () => {
  it('aponta raia sem nome e nome repetido, sem diferença de maiúsculas', () => {
    expect(
      laneIssues([
        { id: 'a', name: 'Vendas', width: LANE_WIDTH },
        { id: 'b', name: ' vendas ', width: LANE_WIDTH },
        { id: 'c', name: '', width: LANE_WIDTH },
      ]).map((issue) => issue.key),
    ).toEqual(['duplicate-lane:b', 'unnamed-lane:c']);
  });
});
