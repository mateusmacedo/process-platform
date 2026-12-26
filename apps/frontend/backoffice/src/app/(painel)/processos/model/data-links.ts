import { kindOf, specOf } from './block-specs';
import {
  type BlockKind,
  type Graph,
  type GraphEdge,
  type GraphNode,
  INPUT_HANDLE,
  OUTPUT_HANDLE,
} from './blocks';
import { outputHandles } from './ports';

/** O que a etapa faz com o dado: a linha que sai do objeto é leitura, e a que chega nele, gravação. */
export type DataUse = 'read' | 'write';

const READ_AND_WRITE: readonly DataUse[] = ['read', 'write'];

/** WHY: no BPMN, o evento que captura só tem saída de dados, e o que lança, só entrada. */
const EVENT_USE: Readonly<Partial<Record<BlockKind, readonly DataUse[]>>> = {
  start: ['write'],
  'wait-event': ['write'],
  timer: ['write'],
  exception: ['write'],
  'throw-event': ['read'],
  end: ['read'],
};

export function isDataObject(node: Pick<GraphNode, 'type'>): boolean {
  return kindOf(node) === 'data-object';
}

/** O que o bloco pode fazer com um dado; vazio para o que não é atividade nem evento. */
export function dataUsesOf(node: Pick<GraphNode, 'type'>): readonly DataUse[] {
  const kind = kindOf(node);
  if (specOf(kind).category === 'activities') {
    return READ_AND_WRITE;
  }
  return EVENT_USE[kind] ?? [];
}

/** Os blocos das duas pontas de uma ligação; `undefined` para o que não existe mais. */
export interface LinkEnds<
  N extends Pick<GraphNode, 'type'> = Pick<GraphNode, 'type'>,
> {
  readonly source: N | undefined;
  readonly target: N | undefined;
}

/**
 * O que a ligação diz do dado, ou `undefined` quando ela é do fluxo. É aqui, e só aqui, que se decide se uma ligação é
 * de dados: basta uma das pontas ser um objeto de dados.
 */
export function dataUseOf({ source, target }: LinkEnds): DataUse | undefined {
  if (source !== undefined && isDataObject(source)) {
    return 'read';
  }
  return target !== undefined && isDataObject(target) ? 'write' : undefined;
}

/**
 * As ligações por onde o fluxo passa: todas, menos as de dados. Toda regra que segue o fluxo parte daqui, para o objeto
 * de dados não mudar o caminho, os ciclos nem os dados que uma etapa enxerga.
 */
export function flowEdges<E extends GraphEdge>(
  graph: Graph<GraphNode, E>,
): readonly E[] {
  const objects = new Set<string>();
  for (const node of graph.nodes) {
    if (isDataObject(node)) {
      objects.add(node.id);
    }
  }
  if (objects.size === 0) {
    return graph.edges;
  }
  return graph.edges.filter(
    (edge) => !objects.has(edge.source) && !objects.has(edge.target),
  );
}

export type DataLinkProblem =
  | 'data-end'
  | 'data-write-only'
  | 'data-read-only'
  | 'duplicate';

export interface DataLinkParams {
  readonly source: GraphNode;
  readonly target: GraphNode;
  readonly use: DataUse;
  /** As outras ligações do desenho, para a mesma não se repetir. */
  readonly others: readonly GraphEdge[];
}

/** Motivo para recusar a ligação de dados, ou `null` quando ela pode ser criada. */
export function dataLinkProblem(
  params: DataLinkParams,
): DataLinkProblem | null {
  const { source, target, use, others } = params;
  const uses = dataUsesOf(use === 'read' ? target : source);
  if (uses.length === 0) {
    return 'data-end';
  }
  if (!uses.includes(use)) {
    return use === 'read' ? 'data-write-only' : 'data-read-only';
  }
  const isRepeated = others.some(
    (edge) => edge.source === source.id && edge.target === target.id,
  );
  return isRepeated ? 'duplicate' : null;
}

type LinkRequest = Omit<GraphEdge, 'id' | 'selected'>;

export interface SettledLinkParams<L extends LinkRequest> {
  readonly graph: Graph;
  readonly link: L;
}

/**
 * A ligação com os pontos em que ela é gravada: a do fluxo, como veio; a de dados, da primeira saída da origem à
 * entrada.
 *
 * WHY: quem arrasta de "Aprovado" ou de "Prazo expirado" quer dizer que a etapa grava o dado, e não que ela o grava só
 * por ali; e a primeira saída existe sempre, então a ligação não some junto com um prazo apagado.
 */
export function settledLink<L extends LinkRequest>({
  graph,
  link,
}: SettledLinkParams<L>): L {
  const source = graph.nodes.find((node) => node.id === link.source);
  const target = graph.nodes.find((node) => node.id === link.target);
  const use = dataUseOf({ source, target });
  if (source === undefined || use === undefined) {
    return link;
  }
  const [firstOutput = OUTPUT_HANDLE] = outputHandles(source);
  return { ...link, sourceHandle: firstOutput, targetHandle: INPUT_HANDLE };
}
