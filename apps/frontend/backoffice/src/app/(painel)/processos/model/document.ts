import {
  type Graph,
  type GraphEdge,
  type GraphNode,
  hasRole,
  kindOf,
} from './blocks';
import { BLOCK_SIZE, GRID_STEP, snapToGrid } from './geometry';
import type { ProcessIssue } from './issues';

/** Coluna de um papel responsável; as raias ficam lado a lado a partir de x = 0, na ordem da lista. */
export interface Lane {
  readonly id: string;
  readonly name: string;
  readonly width: number;
}

/** Versão do formato do documento; a 2 trocou prazos, durações, canal e desfecho em texto por valores estruturados. */
export const DOCUMENT_VERSION = 2;

/** Tudo o que o editor salva e desfaz: as raias e o grafo do nível raiz (os subprocessos vão dentro dele). */
export interface ProcessDocument<
  N extends GraphNode = GraphNode,
  E extends GraphEdge = GraphEdge,
> {
  readonly version: typeof DOCUMENT_VERSION;
  readonly lanes: readonly Lane[];
  readonly graph: Graph<N, E>;
}

export const LANE_WIDTH = 256;

/** Folga entre o bloco e a borda da raia, de cada lado. */
const LANE_PADDING = GRID_STEP;

/** Menor largura de uma raia: um bloco com a folga dos dois lados, arredondada para a grade. */
export const MIN_LANE_WIDTH = 224;

/** Maior largura que se pede a uma raia; só o conteúdo dela a deixa passar disso. */
export const MAX_LANE_WIDTH = 1600;

export interface LaneBand {
  readonly lane: Lane;
  readonly left: number;
}

/** Cada raia com a borda esquerda dela no canvas. */
export function laneBands(lanes: readonly Lane[]): LaneBand[] {
  const bands: LaneBand[] = [];
  let left = 0;
  for (const lane of lanes) {
    bands.push({ lane, left });
    left += lane.width;
  }
  return bands;
}

export interface LaneAtBlockParams {
  readonly lanes: readonly Lane[];
  readonly x: number;
}

/** Raia que contém o centro de um bloco posicionado em `x`, se houver. */
export function laneAtBlock(params: LaneAtBlockParams): Lane | undefined {
  const center = params.x + BLOCK_SIZE.width / 2;
  for (const band of laneBands(params.lanes)) {
    const right = band.left + band.lane.width;
    if (center >= band.left && center < right) {
      return band.lane;
    }
  }
  return undefined;
}

interface DocumentParams<N extends GraphNode, E extends GraphEdge> {
  readonly document: ProcessDocument<N, E>;
}

export interface AddLaneParams<N extends GraphNode, E extends GraphEdge>
  extends DocumentParams<N, E> {
  readonly createId: () => string;
}

/** Raia nova no fim da lista, com nome provisório. */
export function addLane<N extends GraphNode, E extends GraphEdge>(
  params: AddLaneParams<N, E>,
): ProcessDocument<N, E> {
  const { document, createId } = params;
  const lane: Lane = {
    id: createId(),
    name: `Raia ${document.lanes.length + 1}`,
    width: LANE_WIDTH,
  };
  return { ...document, lanes: [...document.lanes, lane] };
}

interface AssignRoleParams<N extends GraphNode> {
  readonly node: N;
  readonly lane: Lane;
}

/** O bloco dentro da raia; a Tarefa humana e a Aprovação passam a ter o papel da raia como responsável. */
function withLane<N extends GraphNode>(params: AssignRoleParams<N>): N {
  const { node, lane } = params;
  const data = hasRole(kindOf(node))
    ? { ...node.data, laneId: lane.id, role: lane.name }
    : { ...node.data, laneId: lane.id };
  return { ...node, data };
}

export interface RenameLaneParams<N extends GraphNode, E extends GraphEdge>
  extends DocumentParams<N, E> {
  readonly laneId: string;
  readonly name: string;
}

/** Renomeia a raia e atualiza o papel das Tarefas humanas e das Aprovações dentro dela. */
export function renameLane<N extends GraphNode, E extends GraphEdge>(
  params: RenameLaneParams<N, E>,
): ProcessDocument<N, E> {
  const { document, laneId, name } = params;
  const current = document.lanes.find((lane) => lane.id === laneId);
  if (!current) {
    return document;
  }
  const lane = { ...current, name };
  const lanes = document.lanes.map((candidate) =>
    candidate.id === laneId ? lane : candidate,
  );
  const nodes: N[] = [];
  for (const node of document.graph.nodes) {
    if (node.data.laneId === laneId) {
      nodes.push(withLane({ node, lane }));
    } else {
      nodes.push(node);
    }
  }
  return { ...document, lanes, graph: { ...document.graph, nodes } };
}

export type LaneDirection = 'before' | 'after';

export interface MoveLaneParams<N extends GraphNode, E extends GraphEdge>
  extends DocumentParams<N, E> {
  readonly laneId: string;
  readonly direction: LaneDirection;
}

interface ReorderedLanesParams {
  readonly lanes: readonly Lane[];
  readonly laneId: string;
  readonly direction: LaneDirection;
}

function reorderedLanes(params: ReorderedLanesParams): Lane[] | null {
  const { lanes, laneId, direction } = params;
  const index = lanes.findIndex((lane) => lane.id === laneId);
  const swapWith = direction === 'before' ? index - 1 : index + 1;
  const lane = lanes[index];
  const neighbor = lanes[swapWith];
  if (index < 0 || lane === undefined || neighbor === undefined) {
    return null;
  }
  const result = [...lanes];
  result[index] = neighbor;
  result[swapWith] = lane;
  return result;
}

function leftsById(lanes: readonly Lane[]): Map<string, number> {
  const lefts = new Map<string, number>();
  for (const band of laneBands(lanes)) {
    lefts.set(band.lane.id, band.left);
  }
  return lefts;
}

/** Troca a raia de lugar com a vizinha; os blocos das duas acompanham as colunas. */
export function moveLane<N extends GraphNode, E extends GraphEdge>(
  params: MoveLaneParams<N, E>,
): ProcessDocument<N, E> {
  const { document } = params;
  const lanes = reorderedLanes({ ...params, lanes: document.lanes });
  if (lanes === null) {
    return document;
  }
  const oldLefts = leftsById(document.lanes);
  const newLefts = leftsById(lanes);
  const nodes: N[] = [];
  for (const node of document.graph.nodes) {
    const laneId = node.data.laneId;
    const oldLeft = laneId === undefined ? undefined : oldLefts.get(laneId);
    const newLeft = laneId === undefined ? undefined : newLefts.get(laneId);
    if (oldLeft === undefined || newLeft === undefined || node.parentId) {
      nodes.push(node);
      continue;
    }
    const position = {
      x: node.position.x + newLeft - oldLeft,
      y: node.position.y,
    };
    nodes.push({ ...node, position });
  }
  return { ...document, lanes, graph: { ...document.graph, nodes } };
}

/** Valor arredondado para cima até a grade, para a folga nunca ficar menor que a pedida. */
function snapUp(value: number): number {
  return Math.ceil(value / GRID_STEP) * GRID_STEP;
}

function centerOf(node: GraphNode): number {
  return node.position.x + BLOCK_SIZE.width / 2;
}

interface WidenLaneParams<N extends GraphNode, E extends GraphEdge>
  extends DocumentParams<N, E> {
  readonly laneId: string;
  /** Quanto a largura muda; negativo estreita. */
  readonly delta: number;
  /** Os blocos com o centro daqui para a direita acompanham a mudança. */
  readonly from: number;
}

/**
 * Muda a largura da raia e desloca os blocos que estão de `from` para a direita, para cada um continuar na coluna em
 * que estava. O evento preso a um bloco tem posição relativa ao dono e vai junto sem ser mexido.
 */
function widenLane<N extends GraphNode, E extends GraphEdge>(
  params: WidenLaneParams<N, E>,
): ProcessDocument<N, E> {
  const { document, laneId, delta, from } = params;
  const lanes = document.lanes.map((lane) =>
    lane.id === laneId ? { ...lane, width: lane.width + delta } : lane,
  );
  const nodes: N[] = [];
  for (const node of document.graph.nodes) {
    if (node.parentId || centerOf(node) < from) {
      nodes.push(node);
      continue;
    }
    const position = { x: node.position.x + delta, y: node.position.y };
    nodes.push({ ...node, position });
  }
  return { ...document, lanes, graph: { ...document.graph, nodes } };
}

interface LaneContentParams {
  readonly nodes: readonly GraphNode[];
  readonly band: LaneBand;
}

/** Largura que a raia precisa para conter, com a folga, os blocos cujo centro está nela. */
function contentWidth({ nodes, band }: LaneContentParams): number {
  const right = band.left + band.lane.width;
  let needed = MIN_LANE_WIDTH;
  for (const node of nodes) {
    const center = centerOf(node);
    const inside = !node.parentId && center >= band.left && center < right;
    if (inside) {
      const end = node.position.x + BLOCK_SIZE.width + LANE_PADDING;
      needed = Math.max(needed, end - band.left);
    }
  }
  return snapUp(needed);
}

export interface ResizeLaneParams<N extends GraphNode, E extends GraphEdge>
  extends DocumentParams<N, E> {
  readonly laneId: string;
  /** Largura pedida, em pixels do canvas. */
  readonly width: number;
}

/**
 * Muda a largura da raia, e as colunas à direita acompanham com os blocos delas. A largura fica na grade, até o teto,
 * e nunca menor que o mínimo nem que os blocos que a raia contém: um bloco para fora da coluna trocaria de papel sem
 * ninguém pedir.
 */
export function resizeLane<N extends GraphNode, E extends GraphEdge>(
  params: ResizeLaneParams<N, E>,
): ProcessDocument<N, E> {
  const { document, laneId, width } = params;
  const band = laneBands(document.lanes).find(
    (candidate) => candidate.lane.id === laneId,
  );
  if (!band) {
    return document;
  }
  const minimum = contentWidth({ nodes: document.graph.nodes, band });
  const asked = Math.min(MAX_LANE_WIDTH, snapToGrid(width));
  const next = Math.max(minimum, asked);
  const delta = next - band.lane.width;
  if (delta === 0) {
    return document;
  }
  const from = band.left + band.lane.width;
  return widenLane({ document, laneId, delta, from });
}

interface GrowLaneForParams<N extends GraphNode, E extends GraphEdge>
  extends DocumentParams<N, E> {
  readonly nodeId: string;
}

interface BandOfBlockParams {
  readonly lanes: readonly Lane[];
  readonly node: GraphNode;
}

/** A raia em que o bloco está, com a borda esquerda dela. */
function bandOfBlock({ lanes, node }: BandOfBlockParams): LaneBand | undefined {
  const lane = laneAtBlock({ lanes, x: node.position.x });
  if (!lane) {
    return undefined;
  }
  return laneBands(lanes).find((candidate) => candidate.lane.id === lane.id);
}

/** A raia do bloco cresce do lado em que ele passou da borda; o lado esquerdo empurra também o conteúdo da raia. */
function growLaneFor<N extends GraphNode, E extends GraphEdge>(
  params: GrowLaneForParams<N, E>,
): ProcessDocument<N, E> {
  const { nodeId } = params;
  let document = params.document;
  const dropped = document.graph.nodes.find((node) => node.id === nodeId);
  if (!dropped || dropped.parentId) {
    return document;
  }
  const band = bandOfBlock({ lanes: document.lanes, node: dropped });
  if (!band) {
    return document;
  }
  const laneId = band.lane.id;
  const overLeft = band.left + LANE_PADDING - dropped.position.x;
  if (overLeft > 0) {
    const delta = snapUp(overLeft);
    document = widenLane({ document, laneId, delta, from: band.left });
  }
  const placed = document.graph.nodes.find((node) => node.id === nodeId);
  const current = laneBands(document.lanes).find(
    (candidate) => candidate.lane.id === laneId,
  );
  if (!placed || !current) {
    return document;
  }
  const right = current.left + current.lane.width;
  const overRight = placed.position.x + BLOCK_SIZE.width + LANE_PADDING - right;
  if (overRight > 0) {
    const delta = snapUp(overRight);
    document = widenLane({ document, laneId, delta, from: right });
  }
  return document;
}

export interface GrowLanesParams<N extends GraphNode, E extends GraphEdge>
  extends DocumentParams<N, E> {
  readonly nodeIds: readonly string[];
}

/**
 * Depois de um arraste: a raia cresce para conter o bloco que passou da borda dela sem mudar de raia, e as colunas à
 * direita se deslocam junto. Quem decide a raia do bloco continua sendo o centro dele.
 */
export function growLanesToFit<N extends GraphNode, E extends GraphEdge>(
  params: GrowLanesParams<N, E>,
): ProcessDocument<N, E> {
  let document = params.document;
  for (const nodeId of params.nodeIds) {
    document = growLaneFor({ document, nodeId });
  }
  return document;
}

export interface AssignLaneParams<N extends GraphNode, E extends GraphEdge>
  extends DocumentParams<N, E> {
  readonly nodeId: string;
  readonly laneId: string;
}

/** Leva o bloco para a raia: grava a raia, atualiza o responsável e, se estiver fora da coluna, centraliza nela. */
export function assignLane<N extends GraphNode, E extends GraphEdge>(
  params: AssignLaneParams<N, E>,
): ProcessDocument<N, E> {
  const { document, nodeId, laneId } = params;
  const band = laneBands(document.lanes).find(
    (candidate) => candidate.lane.id === laneId,
  );
  const node = document.graph.nodes.find(
    (candidate) => candidate.id === nodeId,
  );
  if (!band || !node || node.parentId) {
    return document;
  }
  let moved = withLane({ node, lane: band.lane });
  const inside = laneAtBlock({ lanes: document.lanes, x: node.position.x });
  if (inside?.id !== laneId) {
    const x = snapToGrid(band.left + (band.lane.width - BLOCK_SIZE.width) / 2);
    moved = { ...moved, position: { x, y: node.position.y } };
  }
  const nodes = document.graph.nodes.map((candidate) =>
    candidate.id === nodeId ? moved : candidate,
  );
  return { ...document, graph: { ...document.graph, nodes } };
}

export interface SyncLanesParams<N extends GraphNode, E extends GraphEdge>
  extends DocumentParams<N, E> {
  readonly nodeIds: readonly string[];
}

/** Depois de um arraste: cada bloco movido passa a pertencer à raia em que caiu (ou a nenhuma, fora das colunas). */
export function syncLanesFromPosition<N extends GraphNode, E extends GraphEdge>(
  params: SyncLanesParams<N, E>,
): ProcessDocument<N, E> {
  const { document, nodeIds } = params;
  if (document.lanes.length === 0) {
    return document;
  }
  let changed = false;
  const nodes: N[] = [];
  for (const node of document.graph.nodes) {
    const moved = nodeIds.includes(node.id) && !node.parentId;
    if (!moved) {
      nodes.push(node);
      continue;
    }
    const lane = laneAtBlock({ lanes: document.lanes, x: node.position.x });
    if (lane?.id === node.data.laneId) {
      nodes.push(node);
      continue;
    }
    changed = true;
    if (lane) {
      nodes.push(withLane({ node, lane }));
    } else {
      nodes.push({ ...node, data: { ...node.data, laneId: undefined } });
    }
  }
  if (!changed) {
    return document;
  }
  return { ...document, graph: { ...document.graph, nodes } };
}

/** Nome comparável de raia: sem espaços nas pontas e sem diferença de maiúsculas. */
export function laneKey(name: string): string {
  return name.trim().toLocaleLowerCase('pt-BR');
}

/** Raias sem nome ou com nome repetido deixam o papel responsável ambíguo. */
export function laneIssues(lanes: readonly Lane[]): ProcessIssue[] {
  const issues: ProcessIssue[] = [];
  const seen = new Set<string>();
  for (let index = 0; index < lanes.length; index += 1) {
    const lane = lanes[index];
    if (lane === undefined) {
      continue;
    }
    const key = laneKey(lane.name);
    if (key === '') {
      issues.push({
        key: `unnamed-lane:${lane.id}`,
        severity: 'error',
        message: `A raia ${index + 1} está sem nome.`,
      });
    } else if (seen.has(key)) {
      issues.push({
        key: `duplicate-lane:${lane.id}`,
        severity: 'error',
        message: `Há mais de uma raia chamada "${lane.name.trim()}".`,
      });
    }
    seen.add(key);
  }
  return issues;
}
