import type { Graph, GraphNode, LinkData } from './blocks';
import type { ProcessDocument } from './document';
import { parseDocument, serializeDocument } from './draft';
import type { LabeledEdge } from './editing';
import { block, link } from './test-graph';

const ANCHORS = {
  source: { side: 'right', at: 0.5 },
  target: { side: 'left', at: 0.25 },
} as const;

/** Início > Fim, com os dados pedidos na conexão. */
function flow(data?: LinkData): Graph<GraphNode, LabeledEdge> {
  const edge = link({ source: 'start', target: 'end' });
  return {
    nodes: [
      block({ id: 'start', type: 'start' }),
      block({ id: 'end', type: 'end' }),
    ],
    edges: [data === undefined ? edge : { ...edge, data }],
  };
}

function documentOf(
  graph: Graph<GraphNode, LabeledEdge>,
): ProcessDocument<GraphNode, LabeledEdge> {
  return { version: 2, lanes: [], graph };
}

function savedData(text: string): unknown {
  return JSON.parse(text).graph.edges[0].data;
}

function reopenedData(text: string): unknown {
  const edge = parseDocument(text)?.document.graph.edges[0];
  return (edge as LabeledEdge | undefined)?.data;
}

/** O texto de um rascunho com o que vier em `anchors`, na forma que o serviço devolveria. */
function draftWith(anchors: unknown): string {
  const { nodes, edges } = flow();
  const [edge] = edges;
  const data = { label: 'Segue', anchors };
  return JSON.stringify({
    version: 2,
    lanes: [],
    graph: { nodes, edges: [{ ...edge, data }] },
  });
}

describe('ciclo salvar e reabrir das conexões presas na borda', () => {
  it.each([
    ['com as duas pontas presas e nome', { label: 'Segue', anchors: ANCHORS }],
    ['só com a origem presa', { anchors: { source: ANCHORS.source } }],
    ['só com o destino preso', { anchors: { target: ANCHORS.target } }],
    ['só com o nome', { label: 'Segue' }],
  ])('devolve igual a conexão %s', (_state, data: LinkData) => {
    const text = serializeDocument(documentOf(flow(data)));

    expect(savedData(text)).toEqual(data);
    expect(reopenedData(text)).toStrictEqual(data);
    expect(parseDocument(text)?.adjusted).toBe(0);
  });

  it('grava o mesmo texto de antes para a conexão sem nome e sem ponta presa', () => {
    const plain = serializeDocument(documentOf(flow()));

    expect(plain).not.toContain('anchors');
    expect(savedData(plain)).toBeUndefined();
    expect(serializeDocument(documentOf(flow({})))).toBe(plain);
  });

  it('grava o mesmo texto qualquer que seja a ordem em que os dados foram editados', () => {
    const named = serializeDocument(
      documentOf(flow({ label: 'Segue', anchors: ANCHORS })),
    );
    const anchoredFirst = serializeDocument(
      documentOf(flow({ anchors: ANCHORS, label: 'Segue' })),
    );

    expect(anchoredFirst).toBe(named);
  });

  it('mantém as pontas presas dentro do subprocesso', () => {
    const process = flow({ anchors: ANCHORS });
    const outer: ProcessDocument = {
      version: 2,
      lanes: [],
      graph: {
        nodes: [block({ id: 'sub', type: 'subprocess', data: { process } })],
        edges: [],
      },
    };

    const reopened = parseDocument(serializeDocument(outer));
    const inner = reopened?.document.graph.nodes[0]?.data.process;

    expect(inner?.edges[0]).toMatchObject({ data: { anchors: ANCHORS } });
  });
});

describe('parseDocument com pontas presas fora da regra', () => {
  it('tira a ponta ilegível, mantém a outra e o nome, e conta o ajuste', () => {
    const text = draftWith({
      source: { side: 'middle', at: 2 },
      target: ANCHORS.target,
    });

    expect(reopenedData(text)).toStrictEqual({
      label: 'Segue',
      anchors: { target: ANCHORS.target },
    });
    expect(parseDocument(text)?.adjusted).toBe(1);
  });

  it('abre o rascunho mesmo quando as âncoras não são um objeto', () => {
    const text = draftWith('esquerda');

    expect(reopenedData(text)).toStrictEqual({ label: 'Segue' });
    expect(parseDocument(text)?.adjusted).toBe(1);
  });
});
