import { isOutOfFlow, kindOf } from './block-specs';
import type { Graph, GraphEdge, GraphNode, Point } from './blocks';
import { followingObjects } from './data-object-layout';
import { LANE_WIDTH, type Lane, laneBands } from './document';
import { BLOCK_SIZE, GRID_STEP, snapToGrid } from './geometry';

const ROW_STEP = BLOCK_SIZE.height + 4 * GRID_STEP;
const COLUMN_GAP = 3 * GRID_STEP;
/** Espaço no topo das raias para o nome delas. */
const LANE_HEADER = 4 * GRID_STEP;
/** Grupo dos blocos sem raia quando o processo tem raias: eles ficam numa coluna depois da última. */
const NO_LANE = '';

type Links = Map<string, string[]>;

interface FlowLinks {
  readonly forward: Links;
  readonly backward: Links;
}

/** Ligações entre os blocos organizáveis; a conexão que sai de uma exceção conta como saindo da tarefa dela. */
interface LayoutLinksParams {
  readonly ids: ReadonlySet<string>;
  readonly nodes: readonly GraphNode[];
  readonly edges: readonly GraphEdge[];
}

function layoutLinks(params: LayoutLinksParams): Links {
  const { ids, nodes, edges } = params;
  const ownerOf = new Map<string, string>();
  for (const node of nodes) {
    if (node.parentId !== undefined) {
      ownerOf.set(node.id, node.parentId);
    }
  }
  const links: Links = new Map();
  for (const id of ids) {
    links.set(id, []);
  }
  for (const edge of edges) {
    const source = ownerOf.get(edge.source) ?? edge.source;
    if (ids.has(source) && ids.has(edge.target) && source !== edge.target) {
      links.get(source)?.push(edge.target);
    }
  }
  return links;
}

/** Separa as ligações que voltam para trás (os retornos do processo), para as camadas não entrarem em ciclo. */
interface SplitBackLinksParams {
  readonly order: readonly string[];
  readonly links: Links;
}

function splitBackLinks(params: SplitBackLinksParams): FlowLinks {
  const { order, links } = params;
  const forward: Links = new Map();
  const backward: Links = new Map();
  for (const id of order) {
    forward.set(id, []);
    backward.set(id, []);
  }
  const state = new Map<string, 'open' | 'done'>();
  const visit = (id: string) => {
    state.set(id, 'open');
    for (const next of links.get(id) ?? []) {
      const nextState = state.get(next);
      if (nextState === 'open') {
        backward.get(id)?.push(next);
        continue;
      }
      forward.get(id)?.push(next);
      if (nextState === undefined) {
        visit(next);
      }
    }
    state.set(id, 'done');
  };
  for (const id of order) {
    if (!state.has(id)) {
      visit(id);
    }
  }
  return { forward, backward };
}

/** Camada de cada bloco: o caminho mais longo desde um bloco sem antecessor, sem contar os retornos. */
interface LayersOfParams {
  readonly order: readonly string[];
  readonly forward: Links;
}

function layersOf(params: LayersOfParams): Map<string, number> {
  const { order, forward } = params;
  const incoming = new Map<string, number>();
  for (const id of order) {
    incoming.set(id, 0);
  }
  for (const targets of forward.values()) {
    for (const target of targets) {
      incoming.set(target, (incoming.get(target) ?? 0) + 1);
    }
  }
  const layer = new Map<string, number>();
  const ready = order.filter((id) => incoming.get(id) === 0);
  for (const id of ready) {
    layer.set(id, 0);
  }
  let current = ready.shift();
  while (current !== undefined) {
    const currentLayer = layer.get(current) ?? 0;
    for (const target of forward.get(current) ?? []) {
      layer.set(target, Math.max(layer.get(target) ?? 0, currentLayer + 1));
      const remaining = (incoming.get(target) ?? 0) - 1;
      incoming.set(target, remaining);
      if (remaining === 0) {
        ready.push(target);
      }
    }
    current = ready.shift();
  }
  return layer;
}

/** Ordem de visita: o Início primeiro, depois os blocos na ordem em que aparecem na tela, de cima para baixo. */
function visitOrder(nodes: readonly GraphNode[]): string[] {
  const sorted = [...nodes].sort(
    (a, b) => a.position.y - b.position.y || a.position.x - b.position.x,
  );
  const starts = sorted.filter((node) => kindOf(node) === 'start');
  const others = sorted.filter((node) => kindOf(node) !== 'start');
  return [...starts, ...others].map((node) => node.id);
}

interface MeasuredSize {
  readonly width?: number;
}

/** O bloco com a medida que o canvas faz depois de desenhá-lo. */
interface MeasuredNode extends GraphNode {
  readonly measured?: MeasuredSize;
}

function widthOf(node: MeasuredNode): number {
  return node.measured?.width ?? BLOCK_SIZE.width;
}

interface Placement {
  readonly layer: number;
  readonly group: string;
}

const NOWHERE: Placement = { layer: 0, group: NO_LANE };

/** O começo do id de cada vaga reservada; nenhum bloco tem id com espaço. */
const RESERVED = 'vaga ';

interface ReservedPlan {
  readonly order: readonly string[];
  readonly placement: ReadonlyMap<string, Placement>;
  readonly forward: Links;
}

/**
 * A ligação que pula camadas ganha uma vaga em cada camada do caminho, como se passasse por um bloco.
 *
 * WHY: sem a vaga, o bloco sozinho na camada do meio fica no eixo da ligação, que passa por trás dele e deixa o rótulo
 * por cima do nome.
 */
function reserveForLongLinks(plan: ReservedPlan): ReservedPlan {
  const order = [...plan.order];
  const placement = new Map(plan.placement);
  const forward: Links = new Map(plan.order.map((id) => [id, []]));
  for (const [source, targets] of plan.forward) {
    const start = plan.placement.get(source)?.layer ?? 0;
    for (const target of targets) {
      const { layer: end, group } = plan.placement.get(target) ?? NOWHERE;
      let previous = source;
      for (let layer = start + 1; layer < end; layer += 1) {
        const id = `${RESERVED}${source} ${target} ${layer}`;
        order.push(id);
        placement.set(id, { layer, group });
        forward.set(id, []);
        forward.get(previous)?.push(id);
        previous = id;
      }
      forward.get(previous)?.push(target);
    }
  }
  return { order, placement, forward };
}

/** Ordena cada camada pela média da posição dos antecessores na camada de cima, para cruzar menos linhas. */
interface OrderRowsParams {
  readonly order: readonly string[];
  readonly placement: ReadonlyMap<string, Placement>;
  readonly forward: Links;
}

function orderRows(params: OrderRowsParams): Map<string, string[]> {
  const { order, placement, forward } = params;
  const predecessors: Links = new Map();
  for (const [source, targets] of forward) {
    for (const target of targets) {
      const list = predecessors.get(target) ?? [];
      list.push(source);
      predecessors.set(target, list);
    }
  }
  const rows = new Map<string, string[]>();
  const indexOf = new Map<string, number>();
  const deepest = Math.max(0, ...[...placement.values()].map((p) => p.layer));
  for (let layer = 0; layer <= deepest; layer += 1) {
    const inLayer = order.filter((id) => placement.get(id)?.layer === layer);
    const weight = (id: string) => {
      const parents = predecessors.get(id) ?? [];
      if (parents.length === 0) {
        return order.indexOf(id);
      }
      let sum = 0;
      for (const parent of parents) {
        sum += indexOf.get(parent) ?? 0;
      }
      return sum / parents.length;
    };
    const sorted = [...inLayer].sort((a, b) => weight(a) - weight(b));
    for (const id of sorted) {
      const group = placement.get(id)?.group ?? NO_LANE;
      const key = `${group}:${layer}`;
      const row = rows.get(key) ?? [];
      indexOf.set(id, row.length);
      row.push(id);
      rows.set(key, row);
    }
  }
  return rows;
}

export interface AutoLayoutParams<N extends GraphNode, E extends GraphEdge> {
  readonly graph: Graph<N, E>;
  readonly lanes: readonly Lane[];
}

export interface AutoLayoutResult<N extends GraphNode, E extends GraphEdge> {
  readonly graph: Graph<N, E>;
  readonly lanes: readonly Lane[];
}

/** Largura de cada coluna de um grupo: a do bloco mais largo dela, em qualquer camada. */
interface ColumnWidthsParams {
  readonly rows: ReadonlyMap<string, readonly string[]>;
  readonly widths: ReadonlyMap<string, number>;
}

function columnWidths(params: ColumnWidthsParams): Map<string, number[]> {
  const { rows, widths } = params;
  const columns = new Map<string, number[]>();
  for (const [key, row] of rows) {
    const [group = NO_LANE] = key.split(':');
    const groupColumns = columns.get(group) ?? [];
    for (const [index, id] of row.entries()) {
      const width = widths.get(id) ?? BLOCK_SIZE.width;
      groupColumns[index] = Math.max(groupColumns[index] ?? 0, width);
    }
    columns.set(group, groupColumns);
  }
  return columns;
}

/** Largura das colunas lado a lado, com o vão entre elas e um vão de folga de cada lado. */
function paddedWidth(columns: readonly number[]): number {
  let width = COLUMN_GAP;
  for (const column of columns) {
    width += column + COLUMN_GAP;
  }
  return width;
}

/** Largura das raias depois do layout: cabe a linha mais larga de cada uma. */
interface FittedLanesParams {
  readonly lanes: readonly Lane[];
  readonly columns: ReadonlyMap<string, readonly number[]>;
}

function fittedLanes(params: FittedLanesParams): Lane[] {
  const { lanes, columns } = params;
  return lanes.map((lane) => {
    const needed = paddedWidth(columns.get(lane.id) ?? []);
    return { ...lane, width: Math.max(LANE_WIDTH, snapToGrid(needed)) };
  });
}

/** Esquerda e largura de cada grupo: a raia, ou uma coluna livre depois delas para os blocos sem raia. */
interface Area {
  readonly left: number;
  readonly width: number;
}

interface GroupAreasParams {
  readonly lanes: readonly Lane[];
  readonly columns: ReadonlyMap<string, readonly number[]>;
}

function groupAreas(params: GroupAreasParams): Map<string, Area> {
  const { lanes, columns } = params;
  const areas = new Map<string, Area>();
  let right = 0;
  for (const band of laneBands(lanes)) {
    areas.set(band.lane.id, { left: band.left, width: band.lane.width });
    right = band.left + band.lane.width;
  }
  const looseWidth = paddedWidth(columns.get(NO_LANE) ?? []);
  areas.set(NO_LANE, { left: right, width: looseWidth });
  return areas;
}

interface RowPositionsParams {
  readonly row: readonly string[];
  readonly area: Area;
  readonly columns: readonly number[];
  readonly widths: ReadonlyMap<string, number>;
  readonly y: number;
}

/** Posições de uma linha centralizada na área, com cada bloco no meio da coluna dele. */
function rowPositions(params: RowPositionsParams): Map<string, Point> {
  const { row, area, columns, widths, y } = params;
  const used = columns.slice(0, row.length);
  const rowWidth = paddedWidth(used) - 2 * COLUMN_GAP;
  let left = area.left + (area.width - rowWidth) / 2;
  const positions = new Map<string, Point>();
  for (const [index, id] of row.entries()) {
    const column = used[index] ?? BLOCK_SIZE.width;
    const width = widths.get(id) ?? BLOCK_SIZE.width;
    positions.set(id, { x: snapToGrid(left + (column - width) / 2), y });
    left += column + COLUMN_GAP;
  }
  return positions;
}

/**
 * Organiza o processo de cima para baixo em camadas, sem mudar conexões nem raias: cada bloco fica na raia dele, as
 * raias mantêm a ordem e só a largura delas cresce se uma linha não couber. Exceções seguem a tarefa, objetos de dados
 * acompanham a etapa a que estão ligados e anotações ficam.
 */
export function autoLayout<N extends GraphNode, E extends GraphEdge>(
  params: AutoLayoutParams<N, E>,
): AutoLayoutResult<N, E> {
  const { graph, lanes } = params;
  const layoutNodes = graph.nodes.filter(
    (node) => node.parentId === undefined && !isOutOfFlow(kindOf(node)),
  );
  if (layoutNodes.length === 0) {
    return { graph, lanes };
  }
  const ids = new Set(layoutNodes.map((node) => node.id));
  const order = visitOrder(layoutNodes);
  const links = layoutLinks({ ids, nodes: graph.nodes, edges: graph.edges });
  const { forward } = splitBackLinks({ order, links });
  const layers = layersOf({ order, forward });
  const laneIds = new Set(lanes.map((lane) => lane.id));
  const placement = new Map<string, Placement>();
  for (const node of layoutNodes) {
    const laneId = node.data.laneId;
    const group =
      laneId !== undefined && laneIds.has(laneId) ? laneId : NO_LANE;
    placement.set(node.id, { layer: layers.get(node.id) ?? 0, group });
  }
  const rows = orderRows(reserveForLongLinks({ order, placement, forward }));
  const widths = new Map(layoutNodes.map((node) => [node.id, widthOf(node)]));
  const columns = columnWidths({ rows, widths });
  const newLanes =
    lanes.length > 0 ? fittedLanes({ lanes, columns }) : [...lanes];
  const areas = groupAreas({ lanes: newLanes, columns });
  const top = newLanes.length > 0 ? LANE_HEADER : 0;
  const positions = new Map<string, Point>();
  for (const [key, row] of rows) {
    const [group = NO_LANE, layerText = '0'] = key.split(':');
    const area = areas.get(group) ?? { left: 0, width: 0 };
    const placed = rowPositions({
      row,
      area,
      columns: columns.get(group) ?? [],
      widths,
      y: top + Number(layerText) * ROW_STEP,
    });
    for (const [id, position] of placed) {
      positions.set(id, position);
    }
  }
  const followed = followingObjects({ graph, positions });
  const nodes = graph.nodes.map((node) => {
    const position = positions.get(node.id) ?? followed.get(node.id);
    return position === undefined ? node : { ...node, position };
  });
  return { graph: { nodes, edges: graph.edges }, lanes: newLanes };
}
