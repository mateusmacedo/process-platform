import type { Area } from './line-area';
import type { PageBreak, SheetSide } from './page-breaks';
import { COLUMN_SYMBOL, ROW_SYMBOL } from './print-paper';

/** Folga entre dois símbolos vizinhos na mesma borda, em pixels. */
const SYMBOL_GAP = 4;

/** Um símbolo no lugar dele: o centro, em pixels do papel, a partir do canto do desenho. */
export interface PlacedBreak extends PageBreak {
  readonly x: number;
  readonly y: number;
}

const SIDES: readonly SheetSide[] = ['top', 'right', 'bottom', 'left'];

interface SpreadParams {
  /** Posições pedidas, em ordem crescente. */
  readonly positions: readonly number[];
  /** Quanto cada símbolo ocupa da borda. */
  readonly size: number;
  readonly length: number;
}

/**
 * Afasta os símbolos que ficariam um em cima do outro: primeiro para a frente e, se o último passa do fim da borda, de
 * volta para trás.
 */
function spread({ positions, size, length }: SpreadParams): number[] {
  const step = size + SYMBOL_GAP;
  const first = size / 2;
  const pushed: number[] = [];
  let free = first;
  for (const position of positions) {
    const place = Math.max(position, free);
    pushed.push(place);
    free = place + step;
  }
  const settled: number[] = [];
  let ceiling = length - first;
  for (const position of pushed.toReversed()) {
    const place = Math.max(first, Math.min(position, ceiling));
    settled.unshift(place);
    ceiling = place - step;
  }
  return settled;
}

interface SheetFrame {
  readonly area: Area;
  /** Quanto o desenho encolhe no papel. */
  readonly scale: number;
}

interface SidePlacesParams extends SheetFrame {
  readonly side: SheetSide;
  readonly breaks: readonly PageBreak[];
}

/** Os símbolos da borda de cima ou da de baixo, lado a lado. */
function placesOnRow(params: SidePlacesParams): PlacedBreak[] {
  const { side, breaks, area, scale } = params;
  const height = (area.bottom - area.top) * scale;
  const inset = ROW_SYMBOL.height / 2;
  const y = side === 'top' ? inset : height - inset;
  const ordered = breaks.toSorted(
    (first, second) => first.point.x - second.point.x,
  );
  const places = spread({
    positions: ordered.map(({ point }) => (point.x - area.left) * scale),
    size: ROW_SYMBOL.width,
    length: (area.right - area.left) * scale,
  });
  return ordered.map((pageBreak, index) => ({
    ...pageBreak,
    x: places[index],
    y,
  }));
}

/** Os símbolos de uma borda lateral, um embaixo do outro. */
function placesOnColumn(params: SidePlacesParams): PlacedBreak[] {
  const { side, breaks, area, scale } = params;
  const width = (area.right - area.left) * scale;
  const inset = COLUMN_SYMBOL.width / 2;
  const x = side === 'left' ? inset : width - inset;
  const ordered = breaks.toSorted(
    (first, second) => first.point.y - second.point.y,
  );
  const places = spread({
    positions: ordered.map(({ point }) => (point.y - area.top) * scale),
    size: COLUMN_SYMBOL.height,
    length: (area.bottom - area.top) * scale,
  });
  return ordered.map((pageBreak, index) => ({
    ...pageBreak,
    x,
    y: places[index],
  }));
}

export interface PlaceSymbolsParams extends SheetFrame {
  readonly breaks: readonly PageBreak[];
}

/** Onde cada símbolo da folha é desenhado: por dentro da borda que a ligação cruza, sem um cobrir o outro. */
export function placeSymbols(params: PlaceSymbolsParams): PlacedBreak[] {
  const { breaks, area, scale } = params;
  const places: PlacedBreak[] = [];
  for (const side of SIDES) {
    const own = breaks.filter((pageBreak) => pageBreak.side === side);
    const onSide = { side, breaks: own, area, scale };
    const isRow = side === 'top' || side === 'bottom';
    places.push(...(isRow ? placesOnRow(onSide) : placesOnColumn(onSide)));
  }
  return places;
}
