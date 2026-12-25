export type PaperId = 'a4' | 'a3' | 'letter';
export type Orientation = 'portrait' | 'landscape';

export interface Size {
  readonly width: number;
  readonly height: number;
}

interface Paper {
  readonly label: string;
  /** Nome do papel na regra `@page`. */
  readonly pageSize: string;
  /** Lados em milímetros, com a folha em pé. */
  readonly sides: Size;
}

export const PAPERS: Readonly<Record<PaperId, Paper>> = {
  a4: { label: 'A4', pageSize: 'A4', sides: { width: 210, height: 297 } },
  a3: { label: 'A3', pageSize: 'A3', sides: { width: 297, height: 420 } },
  letter: {
    label: 'Carta',
    pageSize: 'letter',
    sides: { width: 215.9, height: 279.4 },
  },
};

export const PAPER_IDS: readonly PaperId[] = ['a4', 'a3', 'letter'];

export const ORIENTATION_LABEL: Readonly<Record<Orientation, string>> = {
  portrait: 'Retrato',
  landscape: 'Paisagem',
};

export const ORIENTATIONS: readonly Orientation[] = ['portrait', 'landscape'];

/** Escalas oferecidas, em porcentagem do tamanho do desenho na tela. */
export const SCALE_PERCENTS: readonly number[] = [100, 75, 50, 25];

/** O que a pessoa escolhe para a folha. */
export interface SheetFormat {
  readonly paper: PaperId;
  readonly orientation: Orientation;
  readonly scalePercent: number;
}

export const DEFAULT_FORMAT: SheetFormat = {
  paper: 'a4',
  orientation: 'portrait',
  scalePercent: 100,
};

/** Margem da folha em milímetros: menos do que isso, muita impressora corta a borda. */
const MARGIN_MM = 10;

/** O CSS conta 96 pixels numa polegada de 25,4 milímetros, na tela e no papel. */
const PIXELS_PER_MM = 96 / 25.4;

/** Altura do cabeçalho da folha, em pixels: o nome do nível e o número da folha. */
export const HEADER_HEIGHT = 32;

/**
 * Quanto o Off-Page Connector ocupa no papel, em pixels: com o texto ao lado nas bordas de cima e de baixo, e com o
 * texto embaixo nas laterais, onde o espaço entre os blocos é menor.
 *
 * NOTE: ele não encolhe com a escala do desenho, para a letra continuar legível.
 */
export const ROW_SYMBOL: Size = { width: 80, height: 24 };
export const COLUMN_SYMBOL: Size = { width: 36, height: 36 };

function printableSide(millimeters: number): number {
  return Math.floor((millimeters - 2 * MARGIN_MM) * PIXELS_PER_MM);
}

/**
 * Área impressa da folha, em pixels, já sem as margens.
 *
 * WHY: arredondada para baixo; uma fração de pixel a mais que o papel faz o navegador soltar uma folha em branco.
 */
export function sheetSize({
  paper,
  orientation,
}: Pick<SheetFormat, 'paper' | 'orientation'>): Size {
  const { sides } = PAPERS[paper];
  const width = printableSide(sides.width);
  const height = printableSide(sides.height);
  return orientation === 'portrait'
    ? { width, height }
    : { width: height, height: width };
}

/** Quanto o desenho encolhe no papel: 1 é o tamanho da tela. */
export function scaleOf({ scalePercent }: SheetFormat): number {
  return scalePercent / 100;
}

/** Quanto do desenho cabe numa folha, nas coordenadas do canvas. */
export function drawingSize(format: SheetFormat): Size {
  const { width, height } = sheetSize(format);
  const scale = scaleOf(format);
  return { width: width / scale, height: (height - HEADER_HEIGHT) / scale };
}

/** A regra `@page` do papel e da orientação escolhidos. */
export function pageRule({ paper, orientation }: SheetFormat): string {
  return `@page { size: ${PAPERS[paper].pageSize} ${orientation}; margin: ${MARGIN_MM}mm; }`;
}
