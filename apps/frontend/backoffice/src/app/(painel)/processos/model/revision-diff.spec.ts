import type { GraphNode } from './blocks';
import { DOCUMENT_VERSION, type ProcessDocument } from './document';
import type { LabeledEdge } from './editing';
import { isSameRevision, revisionDiff } from './revision-diff';
import { block, link } from './test-graph';

interface DocParams {
  readonly nodes: readonly GraphNode[];
  readonly edges?: readonly LabeledEdge[];
  readonly lanes?: ProcessDocument['lanes'];
}

function doc({ nodes, edges = [], lanes = [] }: DocParams): ProcessDocument {
  return {
    version: DOCUMENT_VERSION,
    lanes,
    graph: { nodes: [...nodes], edges: [...edges] },
  };
}

const start = block({ id: 'start', type: 'start', data: { label: 'Início' } });
const review = block({
  id: 'review',
  type: 'human-task',
  data: { label: 'Revisar', role: 'Jurídico' },
});
const end = block({ id: 'end', type: 'end', data: { label: 'Fim' } });
const lanes = [{ id: 'lane-1', name: 'Jurídico', width: 256 }];
const base = doc({
  nodes: [start, review, end],
  edges: [
    link({ source: 'start', target: 'review' }),
    link({ source: 'review', target: 'end' }),
  ],
  lanes,
});

describe('revisionDiff', () => {
  it('não vê mudança só de posição, de seleção ou de largura de raia', () => {
    const moved = doc({
      nodes: [
        start,
        { ...review, position: { x: 400, y: 80 }, selected: true },
        end,
      ],
      edges: base.graph.edges.map((edge) => ({ ...edge, selected: true })),
      lanes: [{ ...lanes[0], width: 512 }] as ProcessDocument['lanes'],
    });

    expect(isSameRevision(revisionDiff({ before: base, after: moved }))).toBe(
      true,
    );
  });

  it('diz o que mudou no bloco, em PT-BR, sem repetir', () => {
    const changed = doc({
      nodes: [
        start,
        {
          ...review,
          type: 'approval',
          parentId: 'x',
          data: {
            ...review.data,
            role: 'Diretoria',
            laneId: 'lane-2',
            extra: 1,
            other: 2,
          },
        } as GraphNode,
        end,
      ],
      edges: base.graph.edges,
      lanes,
    });

    expect(revisionDiff({ before: base, after: changed }).blocks).toEqual([
      {
        nodeId: 'review',
        name: 'Revisar',
        kindLabel: 'Aprovação',
        change: 'changed',
        fields: [
          'tipo',
          'etapa a que está presa',
          'papel',
          'raia',
          'outros dados',
        ],
      },
    ]);
  });

  it('lista blocos, conexões e raias acrescentados e removidos', () => {
    const notify = block({
      id: 'notify',
      type: 'send-message',
      data: { label: 'Avisar' },
    });
    const after = doc({
      nodes: [start, notify, end],
      edges: [
        link({ source: 'start', target: 'notify' }),
        {
          ...link({ source: 'notify', target: 'end' }),
          data: { label: 'aviso enviado' },
        },
      ],
      lanes: [{ id: 'lane-2', name: 'Financeiro', width: 256 }],
    });

    const diff = revisionDiff({ before: base, after });

    expect(diff.blocks.map((item) => [item.change, item.name])).toEqual([
      ['added', 'Avisar'],
      ['removed', 'Revisar'],
    ]);
    expect(
      diff.connections.map((item) => [item.change, item.description]),
    ).toEqual([
      ['added', 'Conexão de Início para Avisar'],
      ['added', 'Conexão de Avisar para Fim, aviso enviado'],
      ['removed', 'Conexão de Início para Revisar'],
      ['removed', 'Conexão de Revisar para Fim'],
    ]);
    expect(diff.lanes.map((item) => [item.change, item.name])).toEqual([
      ['added', 'Financeiro'],
      ['removed', 'Jurídico'],
    ]);
  });

  it('marca como alterada a conexão que trocou de destino ou de rótulo e a raia renomeada', () => {
    const edge = link({ source: 'start', target: 'review' });
    const after = doc({
      nodes: [start, review, end],
      edges: [
        { ...edge, target: 'end' },
        { ...link({ source: 'review', target: 'end' }), data: { label: 'ok' } },
      ],
      lanes: [{ id: 'lane-1', name: 'Jurídico interno', width: 256 }],
    });

    const diff = revisionDiff({ before: base, after });

    expect(diff.connections.map((item) => item.change)).toEqual([
      'changed',
      'changed',
    ]);
    expect(diff.lanes).toEqual([
      {
        laneId: 'lane-1',
        name: 'Jurídico interno',
        change: 'changed',
        previousName: 'Jurídico',
      },
    ]);
  });

  it('nomeia a conexão pelo id quando o bloco da ponta não existe', () => {
    const after = doc({
      nodes: [start],
      edges: [link({ source: 'start', target: 'ghost' })],
    });

    const diff = revisionDiff({ before: doc({ nodes: [start] }), after });

    expect(diff.connections[0]?.description).toBe(
      'Conexão de Início para ghost',
    );
  });
});
