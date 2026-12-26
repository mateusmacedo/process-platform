import { kindOf } from './block-specs';
import type { GraphNode, Point } from './blocks';
import type { AnchorSide } from './edge-anchors';
import { BLOCK_SIZE, EXCEPTION_OVERLAP } from './geometry';
import { EVENT_SIZE, type Size } from './shape-geometry';

/** Um bloco com o tamanho que o canvas mediu; antes disso, vale o nominal. */
export interface MeasuredNode extends GraphNode {
  readonly measured?: Partial<Size>;
}

/** O lugar de um evento de borda: a posição do círculo, relativa à atividade, e o lado em que ele está. */
export interface BoundaryPlace {
  readonly position: Point;
  readonly side: AnchorSide;
}

export interface BoundaryPlaceParams {
  /** A posição do círculo, relativa à atividade. */
  readonly position: Point;
  readonly activity: Size;
}

/** Distância entre dois eventos de borda vizinhos. */
const SPACING = 40;

/** Quanto do círculo fica para fora da atividade. */
const OUTSIDE = EVENT_SIZE - EXCEPTION_OVERLAP;

/** Até onde, em pixels do canvas, o ponto em que a pessoa soltou o evento ainda escolhe um lugar da borda. */
export const BORDER_DROP_REACH = 16;

/** Perto da ponta direita, a posição gravada pode ser a do lado direito de uma atividade que mudou de largura. */
const CORNER_REACH = 8;

/** A ordem decide o empate nos cantos: a borda de baixo é o lugar em que o evento nasce. */
const SIDES: readonly AnchorSide[] = ['bottom', 'top', 'right', 'left'];

/** O tamanho da atividade no canvas. */
export function activitySize({ measured }: MeasuredNode): Size {
  return {
    width: measured?.width ?? BLOCK_SIZE.width,
    height: measured?.height ?? BLOCK_SIZE.height,
  };
}

/** As quatro posições em que o círculo corta a borda da atividade. */
function bordersOf({ width, height }: Size): Record<AnchorSide, number> {
  return {
    top: -OUTSIDE,
    right: width - EXCEPTION_OVERLAP,
    bottom: height - EXCEPTION_OVERLAP,
    left: -OUTSIDE,
  };
}

interface WithinParams {
  readonly value: number;
  readonly min: number;
  readonly max: number;
}

function within({ value, min, max }: WithinParams): number {
  return Math.min(max, Math.max(min, value));
}

interface OnSideParams extends BoundaryPlaceParams {
  readonly side: AnchorSide;
}

/** O ponto daquele lado mais perto da posição. */
function onSide({ position, activity, side }: OnSideParams): BoundaryPlace {
  const { top, right, bottom, left } = bordersOf(activity);
  const x = within({ value: position.x, min: left, max: right });
  const y = within({ value: position.y, min: top, max: bottom });
  const spots: Record<AnchorSide, Point> = {
    top: { x, y: top },
    right: { x: right, y },
    bottom: { x, y: bottom },
    left: { x: left, y },
  };
  return { position: spots[side], side };
}

/** O lugar da borda mais perto da posição: é por ele que o evento anda quando a pessoa o arrasta. */
export function nearestBoundaryPlace(
  params: BoundaryPlaceParams,
): BoundaryPlace {
  const { position } = params;
  const [first, ...others] = SIDES.map((side) => onSide({ ...params, side }));
  const distanceTo = ({ position: spot }: BoundaryPlace) =>
    Math.hypot(spot.x - position.x, spot.y - position.y);
  let best = first;
  for (const place of others) {
    if (distanceTo(place) < distanceTo(best)) {
      best = place;
    }
  }
  return best;
}

/**
 * O lugar do evento gravado, na borda da atividade como ela está desenhada agora.
 *
 * WHY: a atividade cresce com o texto, e a posição foi gravada com a altura que ela tinha. O evento que estava na borda
 * de baixo continua nela, em vez de ir para o lado que ficou mais perto.
 */
export function boundaryPlace(params: BoundaryPlaceParams): BoundaryPlace {
  const { position, activity } = params;
  const { right, left } = bordersOf(activity);
  const wasBelow =
    position.y >= BLOCK_SIZE.height - EXCEPTION_OVERLAP &&
    position.x > left &&
    position.x < right - CORNER_REACH;
  return wasBelow
    ? onSide({ ...params, side: 'bottom' })
    : nearestBoundaryPlace(params);
}

export interface NewBoundaryParams {
  /** A atividade que recebe o evento. */
  readonly owner: MeasuredNode;
  /** Os eventos que já estão na borda dela. */
  readonly attached: readonly GraphNode[];
  /** Onde a pessoa soltou o evento no canvas; sem ele, vale o primeiro lugar livre. */
  readonly droppedAt?: Point;
}

/** O lugar da borda em que a pessoa soltou; `undefined` quando ela soltou no meio da atividade. */
function droppedPlace({
  owner,
  droppedAt,
}: NewBoundaryParams): Point | undefined {
  if (droppedAt === undefined) {
    return undefined;
  }
  const { width, height } = activitySize(owner);
  const at = {
    x: droppedAt.x - owner.position.x,
    y: droppedAt.y - owner.position.y,
  };
  const toBorder = Math.min(at.x, at.y, width - at.x, height - at.y);
  if (toBorder > BORDER_DROP_REACH) {
    return undefined;
  }
  const radius = EVENT_SIZE / 2;
  return nearestBoundaryPlace({
    position: { x: at.x - radius, y: at.y - radius },
    activity: { width, height },
  }).position;
}

/** Os lugares em que o evento novo nasce: a borda de baixo e, cheia ela, a de cima, da direita para a esquerda. */
function birthPlaces(activity: Size): Point[] {
  const { top, bottom } = bordersOf(activity);
  const places: Point[] = [];
  for (const y of [bottom, top]) {
    for (let x = activity.width - SPACING; x >= 0; x -= SPACING) {
      places.push({ x, y });
    }
  }
  return places;
}

/** A posição do evento de borda novo: onde a pessoa soltou ou o primeiro lugar livre da borda. */
export function newBoundaryPosition(params: NewBoundaryParams): Point {
  const dropped = droppedPlace(params);
  if (dropped !== undefined) {
    return dropped;
  }
  const activity = activitySize(params.owner);
  const taken = params.attached.map(
    ({ position }) => boundaryPlace({ position, activity }).position,
  );
  const places = birthPlaces(activity);
  const free = places.find((place) =>
    taken.every(
      (spot) => Math.hypot(spot.x - place.x, spot.y - place.y) >= SPACING,
    ),
  );
  return free ?? places[0];
}

export interface SettleBoundariesParams<N extends MeasuredNode> {
  readonly nodes: readonly N[];
  /** Os blocos que acabaram de se mover. */
  readonly movedIds: ReadonlySet<string>;
}

/** Os blocos com cada evento de borda que se moveu de volta à borda da atividade dele. */
export function settleBoundaries<N extends MeasuredNode>(
  params: SettleBoundariesParams<N>,
): N[] {
  const { nodes, movedIds } = params;
  const byId = new Map(nodes.map((node) => [node.id, node]));
  return nodes.map((node) => {
    const owner = byId.get(node.parentId ?? '');
    const moved = movedIds.has(node.id) && kindOf(node) === 'exception';
    if (!moved || owner === undefined) {
      return node;
    }
    const { position } = nearestBoundaryPlace({
      position: node.position,
      activity: activitySize(owner),
    });
    return { ...node, position };
  });
}
