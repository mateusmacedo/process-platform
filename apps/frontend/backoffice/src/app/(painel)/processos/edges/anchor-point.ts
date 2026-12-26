import type { BlockKind, Point } from '../model/blocks';
import {
  ANCHOR_SIDES,
  type AnchorSide,
  type EdgeAnchor,
  normalizedAnchor,
  SIDE_MIDDLE,
} from '../model/edge-anchors';
import { type ElementFigure, figureOf } from '../model/shape-geometry';

/** A caixa da forma do bloco no canvas, a partir do canto de cima à esquerda. */
export interface BlockBox extends Point {
  readonly width: number;
  readonly height: number;
}

interface RectangleOutline {
  readonly shape: 'rectangle';
  /** Raio dos cantos; o CSS o limita à metade do menor lado, e aqui também. */
  readonly radius: number;
}

interface DiamondOutline {
  readonly shape: 'diamond';
}

/** A borda que a forma mostra dentro da caixa dela. */
export type BlockOutline = RectangleOutline | DiamondOutline;

/** O retângulo das atividades. NOTE: o raio é o `--cui-border-radius`, de `0.375rem`. */
export const CARD_OUTLINE: BlockOutline = { shape: 'rectangle', radius: 6 };

/** O círculo dos eventos: o retângulo com o maior raio que cabe nele. */
export const CIRCLE_OUTLINE: BlockOutline = {
  shape: 'rectangle',
  radius: Number.POSITIVE_INFINITY,
};

/** O losango dos desvios, com os vértices no meio dos lados da caixa da forma. */
export const DIAMOND_OUTLINE: BlockOutline = { shape: 'diamond' };

/** A folha do objeto de dados. NOTE: o canto dobrado fica de fora, porque a dobra é menor do que a ponta da linha. */
export const SHEET_OUTLINE: BlockOutline = { shape: 'rectangle', radius: 0 };

const OUTLINE_BY_FIGURE: Readonly<Record<ElementFigure, BlockOutline>> = {
  circle: CIRCLE_OUTLINE,
  diamond: DIAMOND_OUTLINE,
  rectangle: CARD_OUTLINE,
  sheet: SHEET_OUTLINE,
};

/** O contorno com que o canvas desenha cada tipo de bloco. */
export function outlineOf(kind: BlockKind): BlockOutline {
  return OUTLINE_BY_FIGURE[figureOf(kind)];
}

interface InsetParams {
  readonly outline: BlockOutline;
  /** Onde o ponto está ao longo do lado, a partir do começo dele. */
  readonly along: number;
  readonly length: number;
  /** O tamanho da caixa na outra direção. */
  readonly depth: number;
}

/** Quanto a borda recua para dentro da caixa naquele ponto do lado. */
function insetOf({ outline, along, length, depth }: InsetParams): number {
  const toCorner = Math.min(along, length - along);
  if (outline.shape === 'diamond') {
    return depth / 2 - (toCorner / length) * depth;
  }
  const radius = Math.min(outline.radius, length / 2, depth / 2);
  if (toCorner >= radius) {
    return 0;
  }
  return radius - Math.sqrt(radius ** 2 - (radius - toCorner) ** 2);
}

export interface BlockBorder {
  readonly box: BlockBox;
  readonly outline: BlockOutline;
}

export interface AnchorPointParams extends BlockBorder {
  readonly anchor: EdgeAnchor;
}

function runsAcross(side: AnchorSide): boolean {
  return side === 'top' || side === 'bottom';
}

/** O ponto da borda em que a âncora cai. */
export function anchorPoint(params: AnchorPointParams): Point {
  const { box, outline, anchor } = params;
  const { side, at } = anchor;
  if (runsAcross(side)) {
    const along = at * box.width;
    const inset = insetOf({
      outline,
      along,
      length: box.width,
      depth: box.height,
    });
    const y = side === 'top' ? box.y + inset : box.y + box.height - inset;
    return { x: box.x + along, y };
  }
  const along = at * box.height;
  const inset = insetOf({
    outline,
    along,
    length: box.height,
    depth: box.width,
  });
  const x = side === 'left' ? box.x + inset : box.x + box.width - inset;
  return { x, y: box.y + along };
}

interface DistanceParams {
  readonly from: Point;
  readonly to: Point;
}

function distanceOf({ from, to }: DistanceParams): number {
  return Math.hypot(to.x - from.x, to.y - from.y);
}

export interface NearestAnchorParams extends BlockBorder {
  readonly point: Point;
}

/** Um lugar da borda e a distância dele até o ponto procurado. */
export interface NearestAnchor {
  readonly anchor: EdgeAnchor;
  readonly distance: number;
}

/**
 * Diferença de distância, em pixels do canvas, que não decide entre dois lados. WHY: no canto do cartão, no círculo e no
 * losango, dois lados chegam ao mesmo ponto da borda; vale o que a linha deixa mais de frente.
 */
const SAME_DISTANCE = 0.5;

function offCenter({ at }: EdgeAnchor): number {
  return Math.abs(at - SIDE_MIDDLE);
}

interface CompareParams {
  readonly candidate: NearestAnchor;
  readonly best: NearestAnchor;
}

function isBetter({ candidate, best }: CompareParams): boolean {
  const difference = candidate.distance - best.distance;
  if (Math.abs(difference) > SAME_DISTANCE) {
    return difference < 0;
  }
  return offCenter(candidate.anchor) < offCenter(best.anchor);
}

interface OnSideParams extends NearestAnchorParams {
  readonly side: AnchorSide;
}

/** O lugar daquele lado em frente ao ponto. */
function nearestOnSide(params: OnSideParams): NearestAnchor {
  const { box, outline, point, side } = params;
  const at = runsAcross(side)
    ? (point.x - box.x) / box.width
    : (point.y - box.y) / box.height;
  const anchor = normalizedAnchor({ side, at });
  const spot = anchorPoint({ box, outline, anchor });
  return { anchor, distance: distanceOf({ from: point, to: spot }) };
}

/** O inverso de `anchorPoint`: o lado e a posição mais próximos de um ponto do canvas. */
export function nearestAnchor(params: NearestAnchorParams): NearestAnchor {
  const [first, ...others] = ANCHOR_SIDES;
  let best = nearestOnSide({ ...params, side: first });
  for (const side of others) {
    const candidate = nearestOnSide({ ...params, side });
    if (isBetter({ candidate, best })) {
      best = candidate;
    }
  }
  return best;
}

/** Até onde a borda aceita a ponta solta, para dentro e para fora do bloco, em pixels do canvas. */
export const BORDER_REACH = 12;

/** Distância até um ponto de ligação em que a ponta solta é dele, e não de um lugar escolhido na borda. */
const HANDLE_REACH = 8;

export interface DroppedAnchorParams extends NearestAnchorParams {
  /** O centro do ponto de ligação que recebeu a ponta. */
  readonly handle: Point;
}

/**
 * A âncora da ponta solta sobre a borda. `undefined` quando a pessoa soltou no ponto de ligação, ou perto dele o
 * bastante para o canvas puxar a ponta: aí vale o ponto, sem lugar escolhido.
 */
export function droppedAnchor(
  params: DroppedAnchorParams,
): EdgeAnchor | undefined {
  const { box, outline, handle } = params;
  const { anchor, distance } = nearestAnchor(params);
  if (distance > BORDER_REACH) {
    return undefined;
  }
  const spot = anchorPoint({ box, outline, anchor });
  const isOnHandle = distanceOf({ from: spot, to: handle }) <= HANDLE_REACH;
  return isOnHandle ? undefined : anchor;
}
