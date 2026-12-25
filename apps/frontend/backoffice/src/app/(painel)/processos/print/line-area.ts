import type { Point } from '../model/blocks';

/** Um retângulo do desenho, nas coordenadas do canvas. */
export interface Area {
  readonly left: number;
  readonly top: number;
  readonly right: number;
  readonly bottom: number;
}

export interface Segment {
  readonly from: Point;
  readonly to: Point;
}

/** Os trechos retos de uma linha, na ordem em que ela é percorrida. */
export function segmentsOf(points: readonly Point[]): Segment[] {
  const segments: Segment[] = [];
  let from: Point | undefined;
  for (const to of points) {
    if (from !== undefined) {
      segments.push({ from, to });
    }
    from = to;
  }
  return segments;
}

/** Parte de um trecho, de 0 (o começo dele) a 1 (o fim). */
interface Stretch {
  readonly start: number;
  readonly end: number;
}

const WHOLE: Stretch = { start: 0, end: 1 };

interface AxisParams {
  readonly from: number;
  readonly to: number;
  readonly low: number;
  readonly high: number;
}

/**
 * A parte do trecho entre dois limites, num eixo só; `undefined` quando ele passa por fora.
 *
 * WHY: o limite de cima não conta. Uma linha que corre bem em cima da borda de duas folhas fica numa delas, e não nas
 * duas.
 */
function stretchOnAxis(params: AxisParams): Stretch | undefined {
  const { from, to, low, high } = params;
  if (from === to) {
    return from >= low && from < high ? WHOLE : undefined;
  }
  const atLow = (low - from) / (to - from);
  const atHigh = (high - from) / (to - from);
  const start = Math.max(0, Math.min(atLow, atHigh));
  const end = Math.min(1, Math.max(atLow, atHigh));
  return start < end ? { start, end } : undefined;
}

export interface SegmentInAreaParams {
  readonly segment: Segment;
  readonly area: Area;
}

/** Onde o trecho entra na área, de 0 a 1; `undefined` quando ele não passa por ela. */
export function entryInto(params: SegmentInAreaParams): number | undefined {
  const { segment, area } = params;
  const { from, to } = segment;
  const across = stretchOnAxis({
    from: from.x,
    to: to.x,
    low: area.left,
    high: area.right,
  });
  const down = stretchOnAxis({
    from: from.y,
    to: to.y,
    low: area.top,
    high: area.bottom,
  });
  if (across === undefined || down === undefined) {
    return undefined;
  }
  const start = Math.max(across.start, down.start);
  const end = Math.min(across.end, down.end);
  return start < end ? start : undefined;
}

export interface LineInAreaParams {
  readonly points: readonly Point[];
  readonly area: Area;
}

/** Diz se a linha passa pela área. */
export function passesThrough({ points, area }: LineInAreaParams): boolean {
  return segmentsOf(points).some(
    (segment) => entryInto({ segment, area }) !== undefined,
  );
}

export interface AreaPairParams {
  readonly area: Area;
  readonly other: Area;
}

/** Diz se as duas áreas dividem algum pedaço do desenho; encostar na borda não conta. */
export function overlaps({ area, other }: AreaPairParams): boolean {
  const across = area.left < other.right && other.left < area.right;
  const down = area.top < other.bottom && other.top < area.bottom;
  return across && down;
}
