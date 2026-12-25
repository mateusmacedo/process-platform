import type { Point } from '../model/blocks';
import { entryInto, type Segment, segmentsOf } from './line-area';
import type { EdgeLine, LevelGeometry, PrintSheet } from './print-pages';

/** `out` é onde a ligação sai da folha; `in`, onde ela recomeça. */
export type BreakDirection = 'out' | 'in';

/** Borda da folha por onde a ligação passa. */
export type SheetSide = 'top' | 'right' | 'bottom' | 'left';

/** Um lado do corte de uma ligação, na folha em que ele aparece: o símbolo do Off-Page Connector. */
export interface PageBreak {
  readonly edgeId: string;
  /** A mesma nas duas folhas do par, e de mais nenhum. */
  readonly letter: string;
  readonly direction: BreakDirection;
  /** Número da folha em que este símbolo aparece. */
  readonly sheet: number;
  /** Número da folha em que está o outro símbolo do par. */
  readonly otherSheet: number;
  readonly side: SheetSide;
  /** Onde a ligação cruza a borda, nas coordenadas do canvas. */
  readonly point: Point;
}

const ALPHABET = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ';

/** A letra de cada par, na ordem das planilhas: A, B, ..., Z, AA, AB. */
export function letterOf(index: number): string {
  const last = ALPHABET.charAt(index % ALPHABET.length);
  const rest = Math.floor(index / ALPHABET.length);
  return rest === 0 ? last : `${letterOf(rest - 1)}${last}`;
}

/** A chegada da ligação a uma folha. */
interface Arrival {
  readonly sheet: PrintSheet;
  readonly point: Point;
}

interface PointAtParams {
  readonly segment: Segment;
  /** De 0, o começo do trecho, a 1, o fim. */
  readonly position: number;
}

function pointAt({ segment, position }: PointAtParams): Point {
  const { from, to } = segment;
  return {
    x: from.x + (to.x - from.x) * position,
    y: from.y + (to.y - from.y) * position,
  };
}

/** Onde um trecho entra na folha, de 0 a 1. */
interface SheetEntry {
  readonly sheet: PrintSheet;
  readonly position: number;
}

interface SegmentArrivalsParams {
  readonly segment: Segment;
  readonly sheets: readonly PrintSheet[];
}

/** As folhas por onde o trecho passa, na ordem em que ele as percorre. */
function segmentArrivals(params: SegmentArrivalsParams): Arrival[] {
  const { segment, sheets } = params;
  const entries: SheetEntry[] = [];
  for (const sheet of sheets) {
    const position = entryInto({ segment, area: sheet.area });
    if (position !== undefined) {
      entries.push({ sheet, position });
    }
  }
  entries.sort((first, second) => first.position - second.position);
  return entries.map(({ sheet, position }) => ({
    sheet,
    point: pointAt({ segment, position }),
  }));
}

/** O ponto em que a ligação passa de uma folha para outra. */
interface Crossing {
  readonly from: PrintSheet;
  readonly to: PrintSheet;
  readonly point: Point;
}

interface CrossingsParams {
  readonly line: EdgeLine;
  readonly sheets: readonly PrintSheet[];
}

function crossingsOf({ line, sheets }: CrossingsParams): Crossing[] {
  const crossings: Crossing[] = [];
  let current: PrintSheet | undefined;
  for (const segment of segmentsOf(line.points)) {
    for (const { sheet, point } of segmentArrivals({ segment, sheets })) {
      if (current !== undefined && current !== sheet) {
        crossings.push({ from: current, to: sheet, point });
      }
      current = sheet;
    }
  }
  return crossings;
}

const OPPOSITE: Readonly<Record<SheetSide, SheetSide>> = {
  top: 'bottom',
  right: 'left',
  bottom: 'top',
  left: 'right',
};

/** A borda por onde a ligação sai da primeira folha para entrar na segunda. */
function exitSide({ from, to }: Pick<Crossing, 'from' | 'to'>): SheetSide {
  if (to.area.top >= from.area.bottom) {
    return 'bottom';
  }
  if (to.area.bottom <= from.area.top) {
    return 'top';
  }
  return to.area.left >= from.area.right ? 'right' : 'left';
}

interface PairParams {
  readonly edgeId: string;
  readonly letter: string;
  readonly crossing: Crossing;
}

/** Os dois símbolos de um corte: o de onde a ligação sai e o de onde ela recomeça. */
function pairOf({ edgeId, letter, crossing }: PairParams): PageBreak[] {
  const { from, to, point } = crossing;
  const side = exitSide({ from, to });
  return [
    {
      edgeId,
      letter,
      point,
      direction: 'out',
      side,
      sheet: from.number,
      otherSheet: to.number,
    },
    {
      edgeId,
      letter,
      point,
      direction: 'in',
      side: OPPOSITE[side],
      sheet: to.number,
      otherSheet: from.number,
    },
  ];
}

export interface PageBreaksParams {
  readonly sheets: readonly PrintSheet[];
  readonly levels: readonly LevelGeometry[];
}

/**
 * Os símbolos de todas as folhas: um par por ponto em que uma ligação passa de uma folha para outra, com a mesma letra
 * nas duas e o número da outra. A ligação que atravessa uma folha do meio tem dois pares.
 */
export function pageBreaks({ sheets, levels }: PageBreaksParams): PageBreak[] {
  const breaks: PageBreak[] = [];
  let pairs = 0;
  for (const level of levels) {
    const levelSheets = sheets.filter((sheet) => sheet.levelKey === level.key);
    for (const line of level.lines) {
      for (const crossing of crossingsOf({ line, sheets: levelSheets })) {
        const letter = letterOf(pairs);
        breaks.push(...pairOf({ edgeId: line.id, letter, crossing }));
        pairs += 1;
      }
    }
  }
  return breaks;
}
