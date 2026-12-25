import { type Edge, MarkerType, type Node } from '@xyflow/react';
import {
  acceptsExceptions,
  blockName,
  kindOf,
  specOf,
} from './model/block-specs';
import type {
  BlockData,
  BlockKind,
  Graph,
  GraphEdge,
  GraphNode,
  LinkData,
  Point,
} from './model/blocks';
import { sourceHandleOf } from './model/connections';
import { exceptionLinks } from './model/exceptions';
import { BLOCK_SIZE, EXCEPTION_OVERLAP } from './model/geometry';
import type { ProcessIssue } from './model/issues';
import {
  findOutputPort,
  type OutputPort,
  TRANSITION_TEXT,
  type TransitionMeaning,
} from './model/ports';
import { figureOf } from './model/shape-geometry';

export type ProcessNode = Node<BlockData, BlockKind>;
export type ProcessEdge = Edge<LinkData>;
export type ProcessGraph = Graph<ProcessNode, ProcessEdge>;

/** A ligação do documento com o nome que a pessoa deu a ela; `GraphEdge` só declara as pontas. */
interface NamedEdge extends GraphEdge {
  readonly data?: LinkData;
}

/** Converte o grafo serializável (vindo do servidor) nos nós e conexões que o React Flow recebe. */
export function toProcessGraph(
  graph: Graph<GraphNode, NamedEdge>,
): ProcessGraph {
  return {
    nodes: graph.nodes.map((node) => ({
      id: node.id,
      type: kindOf(node),
      position: node.position,
      data: node.data,
      ...(node.parentId === undefined ? {} : { parentId: node.parentId }),
    })),
    edges: graph.edges.map((edge) => ({
      id: edge.id,
      source: edge.source,
      target: edge.target,
      sourceHandle: edge.sourceHandle ?? null,
      targetHandle: edge.targetHandle ?? null,
      ...(edge.data === undefined ? {} : { data: edge.data }),
    })),
  };
}

/** Canto superior esquerdo de um bloco centralizado em `point`. */
export function blockOrigin(point: Point): Point {
  return {
    x: point.x - BLOCK_SIZE.width / 2,
    y: point.y - BLOCK_SIZE.height / 2,
  };
}

export interface TaskAtPointParams {
  readonly graph: ProcessGraph;
  readonly point: Point;
}

/** A tarefa (ou subprocesso) sob o ponto, que pode receber um Evento de exceção solto ali. */
export function taskAtPoint(
  params: TaskAtPointParams,
): ProcessNode | undefined {
  const { graph, point } = params;
  return graph.nodes.find((node) => {
    if (node.parentId !== undefined || !acceptsExceptions(kindOf(node))) {
      return false;
    }
    const width = node.measured?.width ?? BLOCK_SIZE.width;
    const height = node.measured?.height ?? BLOCK_SIZE.height;
    const insideX =
      point.x >= node.position.x && point.x <= node.position.x + width;
    const insideY =
      point.y >= node.position.y && point.y <= node.position.y + height;
    return insideX && insideY;
  });
}

/** Problemas agrupados pelo id do bloco ou da conexão. */
export function issuesByElement(
  issues: readonly ProcessIssue[],
): ReadonlyMap<string, readonly ProcessIssue[]> {
  const grouped = new Map<string, ProcessIssue[]>();
  for (const issue of issues) {
    const elementId = issue.nodeId ?? issue.edgeId;
    if (elementId === undefined) {
      continue;
    }
    const list = grouped.get(elementId) ?? [];
    list.push(issue);
    grouped.set(elementId, list);
  }
  return grouped;
}

export interface EdgeLabelParams {
  readonly graph: ProcessGraph;
  readonly edge: ProcessEdge;
}

/**
 * Rótulo da conexão: o nome da saída quando ela tem um (ramo, evento recebido, prazo expirado, parecer da aprovação,
 * exceção), senão o rótulo próprio da conexão.
 */
export function edgeLabel(params: EdgeLabelParams): string {
  const { graph, edge } = params;
  const source = graph.nodes.find((node) => node.id === edge.source);
  const port = source
    ? findOutputPort({ node: source, handle: sourceHandleOf(edge) })
    : undefined;
  return port?.label ?? edge.data?.label ?? '';
}

export interface DisplayEdgesParams {
  readonly graph: ProcessGraph;
  readonly issuesById: ReadonlyMap<string, readonly ProcessIssue[]>;
}

/** Os problemas da conexão em texto, para a etiqueta e para o nome dela; `undefined` quando ela não tem nenhum. */
function problemsText(issues: readonly ProcessIssue[]): string | undefined {
  if (issues.length === 0) {
    return undefined;
  }
  const noun = issues.length === 1 ? 'Problema' : 'Problemas';
  const messages = issues.map((issue) => issue.message).join(' ');
  return `${noun}: ${messages}`;
}

/** A origem, o destino, o rótulo e, na conexão que leva a barra, "caminho padrão": o que o sinal diz a quem não o vê. */
function spokenName(display: EdgeDisplay | undefined): string {
  const parts = [display?.description ?? 'conexão'];
  if (display?.text) {
    parts.push(display.text);
  }
  if (display?.mark === 'default') {
    parts.push('caminho padrão');
  }
  const name = parts.join(', ');
  return name.charAt(0).toUpperCase() + name.slice(1);
}

/**
 * Conexões como aparecem no canvas: em degraus, com seta e, nas que quebram as regras, a etiqueta (`label`) com o
 * problema. O nome em PT-BR diz a origem, o destino, o rótulo, o caminho padrão e, na conexão com problema, o mesmo
 * texto da etiqueta.
 */
export function displayEdges(params: DisplayEdgesParams): ProcessEdge[] {
  const { graph, issuesById } = params;
  const displays = edgeDisplays(graph);
  return graph.edges.map((edge) => {
    const name = spokenName(displays.get(edge.id));
    const problems = problemsText(issuesById.get(edge.id) ?? []);
    return {
      ...edge,
      type: 'process',
      markerEnd: { type: MarkerType.ArrowClosed },
      className: problems ? 'process-edge--invalid' : undefined,
      label: problems,
      ariaLabel: problems ? `${name}. ${problems}` : name,
      domAttributes: { 'aria-roledescription': 'conexão' },
    };
  });
}

/** Classe do bloco em destaque por causa do que está selecionado: a exceção da etapa selecionada, ou a etapa dona. */
export const LINKED_CLASS = 'process-linked';

/**
 * Os blocos que se destacam junto com o selecionado: as exceções da etapa selecionada e a etapa dona da exceção
 * selecionada. É o que torna visível a quem a exceção pertence.
 */
function linkedIds(nodes: readonly ProcessNode[]): ReadonlySet<string> {
  const selected = new Set<string>();
  for (const node of nodes) {
    if (node.selected) {
      selected.add(node.id);
    }
  }
  const linked = new Set<string>();
  for (const [exceptionId, link] of exceptionLinks(nodes)) {
    if (selected.has(link.ownerId)) {
      linked.add(exceptionId);
    }
    if (selected.has(exceptionId)) {
      linked.add(link.ownerId);
    }
  }
  return linked;
}

interface AnchorParams {
  readonly node: ProcessNode;
  readonly byId: ReadonlyMap<string, ProcessNode>;
}

/**
 * Posição da exceção presa à borda inferior real da tarefa dona. WHY: a posição gravada supõe a altura padrão do bloco,
 * e a tarefa mais alta (a Aprovação, com duas saídas) cobriria o círculo; o lado continua o gravado. Antes de a tarefa
 * ser medida, e para os outros blocos, vale a posição gravada.
 */
function anchoredPosition({
  node,
  byId,
}: AnchorParams): ProcessNode['position'] {
  if (kindOf(node) !== 'exception' || node.parentId === undefined) {
    return node.position;
  }
  const height = byId.get(node.parentId)?.measured?.height;
  if (height === undefined) {
    return node.position;
  }
  const y = height - EXCEPTION_OVERLAP;
  return y === node.position.y ? node.position : { x: node.position.x, y };
}

/**
 * A caixa invisível do evento e do desvio, que deixa passar o ponteiro. WHY: o React Flow liga o ponteiro na caixa de
 * todo bloco, por estilo direto no elemento; sem isto, o vazio em volta da forma tiraria o clique do que está atrás dele.
 */
const SEE_THROUGH_BOX: ProcessNode['style'] = { pointerEvents: 'none' };

/**
 * Blocos como aparecem no canvas: com o tipo e o nome em PT-BR para o leitor de tela, a etapa dona no nome da exceção,
 * a exceção na borda inferior real da etapa e o destaque de quem está ligado ao bloco selecionado. No evento e no
 * desvio, só a forma e o nome recebem o ponteiro.
 */
export function displayNodes(nodes: readonly ProcessNode[]): ProcessNode[] {
  const links = exceptionLinks(nodes);
  const linked = linkedIds(nodes);
  const byId = new Map(nodes.map((node) => [node.id, node]));
  return nodes.map((node) => {
    const kind = kindOf(node);
    const kindLabel = specOf(kind).label;
    const name = blockName(node);
    const named = name === kindLabel ? name : `${kindLabel}: ${name}`;
    const link = links.get(node.id);
    const ariaLabel = link ? `${named}, presa a ${link.ownerName}` : named;
    return {
      ...node,
      position: anchoredPosition({ node, byId }),
      ariaLabel,
      className: linked.has(node.id) ? LINKED_CLASS : undefined,
      style: figureOf(kind) === 'rectangle' ? undefined : SEE_THROUGH_BOX,
      domAttributes: { 'aria-roledescription': 'bloco' },
    };
  });
}

/** O sinal do BPMN no começo da linha: a barra do caminho padrão ou o losango vazio da condição. */
export type SequenceFlowMark = 'default' | 'conditional';

/** O que a conexão mostra: o texto do rótulo, o significado da transição e a descrição para o leitor de tela. */
export interface EdgeDisplay {
  readonly text: string;
  readonly meaning: TransitionMeaning;
  readonly meaningText: string;
  readonly description: string;
  /** Sem sinal, a linha começa lisa. */
  readonly mark?: SequenceFlowMark;
}

interface FlowMarkParams {
  readonly port: OutputPort | undefined;
  /** O ramo que o bloco de origem segue quando nenhuma condição é atendida. */
  readonly defaultBranchId: string | undefined;
}

/**
 * A barra na ligação do ramo padrão da Decisão e da Decisão inclusiva.
 *
 * NOTE: a condição mora no ramo de um desvio, e a ligação condicional que sai de desvio não leva o losango vazio.
 */
function flowMark({
  port,
  defaultBranchId,
}: FlowMarkParams): SequenceFlowMark | undefined {
  const isDefault =
    port?.meaning === 'condition' && port.id === defaultBranchId;
  return isDefault ? 'default' : undefined;
}

/** Rótulo e significado de cada conexão, pelo id. */
export function edgeDisplays(graph: ProcessGraph): Map<string, EdgeDisplay> {
  const displays = new Map<string, EdgeDisplay>();
  for (const edge of graph.edges) {
    const source = graph.nodes.find((node) => node.id === edge.source);
    const target = graph.nodes.find((node) => node.id === edge.target);
    const port = source
      ? findOutputPort({ node: source, handle: sourceHandleOf(edge) })
      : undefined;
    const meaning = port?.meaning ?? 'next';
    const from = source ? blockName(source) : 'bloco removido';
    const to = target ? blockName(target) : 'bloco removido';
    displays.set(edge.id, {
      text: edgeLabel({ graph, edge }),
      meaning,
      meaningText: TRANSITION_TEXT[meaning],
      description: `conexão de ${from} para ${to}`,
      mark: flowMark({ port, defaultBranchId: source?.data.defaultBranchId }),
    });
  }
  return displays;
}
