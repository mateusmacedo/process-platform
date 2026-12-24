import type {
  ChangedDeclaration,
  DeclarationChanges,
  ProcessDocumentPayload,
  RevisionComparison,
} from '@/shared/api/process-contract';
import { blockName, kindOf, specOf } from './model/block-specs';
import type { Graph, GraphEdge, GraphNode } from './model/blocks';
import { parseDocument } from './model/draft';
import type { LabeledEdge } from './model/editing';

/** O que aconteceu com um bloco ou uma conexão entre os dois lados da comparação. */
export type ComparisonChange = 'added' | 'removed' | 'changed';

export interface BlockChangeView {
  readonly nodeId: string;
  readonly name: string;
  readonly kindLabel: string;
  readonly change: ComparisonChange;
  /** O que mudou no bloco alterado, como o serviço informa. */
  readonly fields: readonly string[];
}

export interface ConnectionChangeView {
  readonly edgeId: string;
  /** "Conexão de X para Y", com o rótulo quando houver. */
  readonly description: string;
  readonly change: ComparisonChange;
}

export interface DeclarationChangeView extends ChangedDeclaration {
  readonly change: ComparisonChange;
}

/** A comparação como a tela a mostra: os blocos, as conexões e as definições que mudaram, com nomes em vez de ids. */
export interface ComparisonView {
  readonly blocks: readonly BlockChangeView[];
  readonly connections: readonly ConnectionChangeView[];
  readonly declarations: readonly DeclarationChangeView[];
}

export function isUnchanged(view: ComparisonView): boolean {
  return (
    view.blocks.length === 0 &&
    view.connections.length === 0 &&
    view.declarations.length === 0
  );
}

const CHANGES: readonly ComparisonChange[] = ['added', 'removed', 'changed'];

function declarationViews(
  changes: DeclarationChanges | undefined,
): DeclarationChangeView[] {
  const views: DeclarationChangeView[] = [];
  for (const change of CHANGES) {
    for (const declaration of changes?.[change] ?? []) {
      views.push({ ...declaration, change });
    }
  }
  return views;
}

function graphOf(document: ProcessDocumentPayload | null): Graph | null {
  if (document === null) {
    return null;
  }
  return parseDocument(JSON.stringify(document))?.document.graph ?? null;
}

function findNode(graph: Graph, nodeId: string): GraphNode | undefined {
  for (const node of graph.nodes) {
    if (node.id === nodeId) {
      return node;
    }
    const inner = node.data.process;
    const found = inner === undefined ? undefined : findNode(inner, nodeId);
    if (found !== undefined) {
      return found;
    }
  }
  return undefined;
}

function findEdge(graph: Graph, edgeId: string): GraphEdge | undefined {
  for (const edge of graph.edges) {
    if (edge.id === edgeId) {
      return edge;
    }
  }
  for (const node of graph.nodes) {
    const inner = node.data.process;
    const found = inner === undefined ? undefined : findEdge(inner, edgeId);
    if (found !== undefined) {
      return found;
    }
  }
  return undefined;
}

/** Os desenhos dos dois lados, de onde saem os nomes: o bloco removido só existe no lado de `from`. */
interface Sides {
  readonly from: Graph | null;
  readonly to: Graph | null;
}

function lookup<T>(
  sides: Sides,
  find: (graph: Graph) => T | undefined,
): T | undefined {
  for (const graph of [sides.to, sides.from]) {
    const found = graph === null ? undefined : find(graph);
    if (found !== undefined) {
      return found;
    }
  }
  return undefined;
}

function blockView(
  sides: Sides,
  nodeId: string,
  change: ComparisonChange,
  fields: readonly string[],
): BlockChangeView {
  const node = lookup(sides, (graph) => findNode(graph, nodeId));
  return {
    nodeId,
    name: node === undefined ? nodeId : blockName(node),
    kindLabel: node === undefined ? '' : specOf(kindOf(node)).label,
    change,
    fields,
  };
}

function nodeName(sides: Sides, nodeId: string): string {
  const node = lookup(sides, (graph) => findNode(graph, nodeId));
  return node === undefined ? nodeId : blockName(node);
}

function connectionView(
  sides: Sides,
  edgeId: string,
  change: ComparisonChange,
): ConnectionChangeView {
  const edge = lookup(sides, (graph) => findEdge(graph, edgeId));
  if (edge === undefined) {
    return { edgeId, description: `Conexão ${edgeId}`, change };
  }
  const source = nodeName(sides, edge.source);
  const target = nodeName(sides, edge.target);
  const base = `Conexão de ${source} para ${target}`;
  const label = (edge as LabeledEdge).data?.label?.trim();
  return {
    edgeId,
    description: label ? `${base}, ${label}` : base,
    change,
  };
}

export interface ComparisonViewParams {
  readonly comparison: RevisionComparison;
  /** O desenho do lado `from` e o do lado `to`; `null` quando não deu para ler, e aí valem os ids. */
  readonly from: ProcessDocumentPayload | null;
  readonly to: ProcessDocumentPayload | null;
}

/** Monta o que a tela mostra: os blocos, as conexões e as definições da comparação, com o nome de cada um. */
export function comparisonView(params: ComparisonViewParams): ComparisonView {
  const { comparison } = params;
  const sides: Sides = { from: graphOf(params.from), to: graphOf(params.to) };
  const { nodes, edges } = comparison;
  const blocks = [
    ...nodes.added.map((id) => blockView(sides, id, 'added', [])),
    ...nodes.removed.map((id) => blockView(sides, id, 'removed', [])),
    ...nodes.changed.map((item) =>
      blockView(sides, item.id, 'changed', item.fields),
    ),
  ];
  const connections = [
    ...edges.added.map((id) => connectionView(sides, id, 'added')),
    ...edges.removed.map((id) => connectionView(sides, id, 'removed')),
    ...edges.changed.map((item) => connectionView(sides, item.id, 'changed')),
  ];
  const declarations = declarationViews(comparison.declarations);
  return { blocks, connections, declarations };
}
