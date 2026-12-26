import { DOCUMENTED_PURCHASE } from '../model/data-object-test-kit';
import { block, decisionBranches, link } from '../model/test-graph';
import {
  DATA_EDGE_CLASS,
  LINKED_CLASS,
  type ProcessGraph,
  toProcessGraph,
} from '../process-graph';
import { RUN_EDGE_TYPE, runEdges, runNodes } from './run-graph';
import type { RunMark } from './run-marks';

const yes = link({ source: 'choice', target: 'review', sourceHandle: 'yes' });
const no = link({ source: 'choice', target: 'done', sourceHandle: 'no' });

const graph: ProcessGraph = toProcessGraph({
  nodes: [
    block({
      id: 'choice',
      type: 'decision',
      data: { label: 'Aprovado?', branches: decisionBranches },
    }),
    block({ id: 'review', type: 'task', data: { label: 'Analisar' } }),
    block({ id: 'done', type: 'end', data: { label: 'Fim' } }),
  ],
  edges: [yes, no],
});

describe('runNodes', () => {
  it('diz o estado da etapa no nome do bloco e dá a ele a moldura da marca', () => {
    const marks = new Map<string, RunMark>([['review', 'active']]);

    const nodes = runNodes({ nodes: graph.nodes, marks });

    expect(nodes.find((node) => node.id === 'review')).toMatchObject({
      ariaLabel: 'Etapa: Analisar, etapa atual',
      className: 'process-run-node process-run-node--active',
      domAttributes: { 'aria-roledescription': 'bloco' },
    });
  });

  it.each<[RunMark, string]>([
    ['waiting', 'Etapa: Analisar, em espera'],
    ['done', 'Etapa: Analisar, concluída'],
    ['raised', 'Etapa: Analisar, borda acionada'],
  ])('nomeia a marca %s', (mark, ariaLabel) => {
    const nodes = runNodes({
      nodes: graph.nodes,
      marks: new Map([['review', mark]]),
    });

    expect(nodes.find((node) => node.id === 'review')?.ariaLabel).toBe(
      ariaLabel,
    );
  });

  it('deixa o bloco sem marca como no editor', () => {
    const nodes = runNodes({ nodes: graph.nodes, marks: new Map() });

    const review = nodes.find((node) => node.id === 'review');
    expect(review?.ariaLabel).toBe('Etapa: Analisar');
    expect(review?.className).toBeUndefined();
  });

  it('soma a moldura da marca ao destaque da exceção da etapa selecionada', () => {
    const late = {
      ...block({ id: 'late', type: 'exception', data: { label: 'Atrasou' } }),
      parentId: 'review',
    };
    const level = toProcessGraph({ nodes: [...graph.nodes, late], edges: [] });
    const selected = level.nodes.map((node) => ({
      ...node,
      selected: node.id === 'review',
    }));

    const nodes = runNodes({
      nodes: selected,
      marks: new Map([['late', 'raised']]),
    });

    expect(nodes.find((node) => node.id === 'late')).toMatchObject({
      ariaLabel: 'Evento de borda: Atrasou, preso a Analisar, borda acionada',
      className: `process-run-node process-run-node--raised ${LINKED_CLASS}`,
    });
  });
});

describe('runEdges', () => {
  it('desenha toda conexão com o tipo do diagrama, sem o botão de inserir do editor', () => {
    const edges = runEdges({ graph, takenEdges: new Set() });

    expect(edges.map((edge) => edge.type)).toEqual([
      RUN_EDGE_TYPE,
      RUN_EDGE_TYPE,
    ]);
  });

  it('diz no nome da conexão que a execução passou por ela e reforça o traço', () => {
    const edges = runEdges({ graph, takenEdges: new Set([yes.id]) });

    expect(edges.find((edge) => edge.id === yes.id)).toMatchObject({
      ariaLabel: 'Conexão de Aprovado? para Analisar, Sim, caminho percorrido',
      className: 'process-run-edge--taken',
      domAttributes: { 'aria-roledescription': 'conexão' },
    });
  });

  it('deixa a conexão não percorrida como no editor', () => {
    const edges = runEdges({ graph, takenEdges: new Set([yes.id]) });

    const other = edges.find((edge) => edge.id === no.id);
    expect(other?.ariaLabel).toBe('Conexão de Aprovado? para Fim, Não');
    expect(other?.className).toBeUndefined();
  });

  it('com um bloco selecionado, destaca as conexões que saem dele, as que chegam e recua as outras', () => {
    const edges = runEdges({
      graph,
      takenEdges: new Set([yes.id]),
      focusId: 'review',
    });
    const reaching = edges.find((edge) => edge.id === yes.id);
    const other = edges.find((edge) => edge.id === no.id);

    expect(reaching?.className).toBe(
      'process-run-edge--taken process-run-edge--in',
    );
    expect(reaching?.ariaLabel).toContain('chega ao bloco selecionado');
    expect(reaching?.zIndex).toBe(1);
    expect(other?.className).toBe('process-run-edge--dim');
    expect(other?.ariaLabel).not.toContain('bloco selecionado');
  });

  it('diz no nome da conexão que ela sai do bloco selecionado', () => {
    const edges = runEdges({
      graph,
      takenEdges: new Set(),
      focusId: 'choice',
    });

    expect(edges.map((edge) => edge.className)).toEqual([
      'process-run-edge--out',
      'process-run-edge--out',
    ]);
    expect(edges[0]?.ariaLabel).toContain('sai do bloco selecionado');
  });

  it('etiqueta com "Sai" e "Chega" as conexões do bloco selecionado, e só elas', () => {
    const leaving = runEdges({
      graph,
      takenEdges: new Set(),
      focusId: 'choice',
    });
    const reaching = runEdges({
      graph,
      takenEdges: new Set([yes.id]),
      focusId: 'review',
    });
    const unselected = runEdges({ graph, takenEdges: new Set([yes.id]) });

    expect(leaving.map((edge) => edge.label)).toEqual(['Sai', 'Sai']);
    expect(reaching.map((edge) => edge.label)).toEqual(['Chega', undefined]);
    expect(unselected.map((edge) => edge.label)).toEqual([
      undefined,
      undefined,
    ]);
  });

  it('mantém a ligação de dados pontilhada, sem a etiqueta de quem sai ou chega', () => {
    const documented = toProcessGraph(DOCUMENTED_PURCHASE);
    const edges = runEdges({
      graph: documented,
      takenEdges: new Set(),
      focusId: 'pay',
    });
    const classOf = (id: string) =>
      edges.find((edge) => edge.id === id)?.className;

    expect(classOf('order-out-pay')).toBe(DATA_EDGE_CLASS);
    expect(classOf('order-out-check')).toBe(
      `${DATA_EDGE_CLASS} process-run-edge--dim`,
    );
    expect(
      edges.find((edge) => edge.id === 'order-out-pay')?.label,
    ).toBeUndefined();
  });

  it('só os blocos se selecionam: nenhuma conexão aceita seleção', () => {
    const edges = runEdges({ graph, takenEdges: new Set() });

    expect(edges.every((edge) => edge.selectable === false)).toBe(true);
  });
});
