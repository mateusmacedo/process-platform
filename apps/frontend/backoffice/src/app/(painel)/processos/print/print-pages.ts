import type { Point } from '../model/blocks';
import { type Lane, laneBands } from '../model/document';
import { GRID_STEP } from '../model/geometry';
import { axisCuts, type Span } from './axis-cuts';
import { type Area, overlaps, passesThrough } from './line-area';
import {
  COLUMN_SYMBOL,
  drawingSize,
  ROW_SYMBOL,
  type SheetFormat,
  scaleOf,
} from './print-paper';

/** Um bloco no desenho, com o tamanho medido. */
export interface BlockArea extends Area {
  readonly id: string;
}

/** O traço de uma ligação, ponto a ponto, da saída de um bloco à entrada do outro. */
export interface EdgeLine {
  readonly id: string;
  readonly points: readonly Point[];
}

export interface LaneArea extends Area {
  readonly id: string;
  readonly name: string;
}

/** Tudo o que ocupa lugar num nível do processo. */
export interface LevelGeometry {
  readonly key: string;
  readonly blocks: readonly BlockArea[];
  /** Os textos fora dos blocos: rótulos das ligações, legendas das exceções e selos da execução. */
  readonly texts: readonly Area[];
  readonly lines: readonly EdgeLine[];
  readonly lanes: readonly LaneArea[];
}

/** Uma folha: a parte do desenho que ela mostra e o que cai nessa parte. */
export interface PrintSheet {
  /** Número da folha na impressão inteira, a partir de 1. */
  readonly number: number;
  readonly levelKey: string;
  readonly area: Area;
  readonly blockIds: readonly string[];
  readonly edgeIds: readonly string[];
}

/** Folga da raia acima do primeiro bloco, onde fica o nome dela, e abaixo do último, como no canvas. */
const LANE_MARGIN = 4 * GRID_STEP;

/** Altura da faixa com o nome da raia. */
const LANE_TITLE_HEIGHT = 2 * GRID_STEP;

/** Folga em volta do desenho, para o contorno de quem está na ponta não ser cortado. */
const DRAWING_MARGIN = GRID_STEP;

/** O menor retângulo que contém todas as áreas. */
function enclosing(areas: readonly Area[]): Area {
  return {
    left: Math.min(...areas.map((area) => area.left)),
    top: Math.min(...areas.map((area) => area.top)),
    right: Math.max(...areas.map((area) => area.right)),
    bottom: Math.max(...areas.map((area) => area.bottom)),
  };
}

export interface LaneAreasParams {
  readonly lanes: readonly Lane[];
  readonly blocks: readonly Area[];
}

/**
 * As raias em volta dos blocos do nível.
 *
 * NOTE: a raia do canvas se estende além do último bloco para sobrar onde soltar o próximo; no papel isso seria folha
 * vazia, então ela termina junto do último bloco.
 */
export function laneAreas({ lanes, blocks }: LaneAreasParams): LaneArea[] {
  if (blocks.length === 0) {
    return [];
  }
  const limits = enclosing(blocks);
  const top = Math.min(0, limits.top - LANE_MARGIN);
  const bottom = limits.bottom + LANE_MARGIN;
  return laneBands(lanes).map(({ lane, left }) => ({
    id: lane.id,
    name: lane.name,
    left,
    top,
    right: left + lane.width,
    bottom,
  }));
}

/** Os limites do nível: o menor retângulo com tudo o que ele desenha; `null` no nível sem blocos. */
export function levelBounds(geometry: LevelGeometry): Area | null {
  const { blocks, texts, lines, lanes } = geometry;
  if (blocks.length === 0) {
    return null;
  }
  const areas: Area[] = [...blocks, ...texts, ...lanes];
  for (const line of lines) {
    for (const { x, y } of line.points) {
      areas.push({ left: x, top: y, right: x, bottom: y });
    }
  }
  const limits = enclosing(areas);
  return {
    left: limits.left - DRAWING_MARGIN,
    top: limits.top - DRAWING_MARGIN,
    right: limits.right + DRAWING_MARGIN,
    bottom: limits.bottom + DRAWING_MARGIN,
  };
}

function widthOf(area: Area): Span {
  return { start: area.left, end: area.right };
}

function heightOf(area: Area): Span {
  return { start: area.top, end: area.bottom };
}

interface AvoidedParams {
  readonly geometry: LevelGeometry;
  readonly spanOf: (area: Area) => Span;
  /** Espaço para o símbolo da ligação cortada entre o bloco e a borda, nas coordenadas do canvas. */
  readonly symbolRoom: number;
}

/**
 * O que o corte evita partir: primeiro os blocos com o espaço do símbolo e os textos; se a folha ficar vazia demais, os
 * blocos e os textos sem esse espaço; por último, só os blocos.
 */
function avoidedSpans(params: AvoidedParams): Span[][] {
  const { geometry, spanOf, symbolRoom } = params;
  const blocks = geometry.blocks.map(spanOf);
  const texts = geometry.texts.map(spanOf);
  const spaced = blocks.map(({ start, end }) => ({
    start: start - symbolRoom,
    end: end + symbolRoom,
  }));
  return [[...spaced, ...texts], [...blocks, ...texts], blocks];
}

export interface LevelAreasParams {
  readonly geometry: LevelGeometry;
  readonly format: SheetFormat;
}

/**
 * As partes do nível, uma por folha, na ordem de leitura: da esquerda para a direita e de cima para baixo. Nível sem
 * blocos não tem nenhuma.
 */
export function levelAreas(params: LevelAreasParams): Area[] {
  const { geometry, format } = params;
  const bounds = levelBounds(geometry);
  if (bounds === null) {
    return [];
  }
  const { width, height } = drawingSize(format);
  const scale = scaleOf(format);
  const columns = axisCuts({
    start: bounds.left,
    end: bounds.right,
    size: width,
    avoided: avoidedSpans({
      geometry,
      spanOf: widthOf,
      symbolRoom: COLUMN_SYMBOL.width / scale,
    }),
  });
  const rows = axisCuts({
    start: bounds.top,
    end: bounds.bottom,
    size: height,
    avoided: avoidedSpans({
      geometry,
      spanOf: heightOf,
      symbolRoom: ROW_SYMBOL.height / scale,
    }),
  });
  const areas: Area[] = [];
  for (const row of rows) {
    for (const column of columns) {
      areas.push({
        left: column.start,
        top: row.start,
        right: column.end,
        bottom: row.end,
      });
    }
  }
  return areas;
}

interface ContentParams {
  readonly geometry: LevelGeometry;
  readonly area: Area;
}

function blocksIn({ geometry, area }: ContentParams): string[] {
  return geometry.blocks
    .filter((block) => overlaps({ area, other: block }))
    .map((block) => block.id);
}

function edgesIn({ geometry, area }: ContentParams): string[] {
  return geometry.lines
    .filter(({ points }) => passesThrough({ points, area }))
    .map((line) => line.id);
}

function hasLaneTitle({ geometry, area }: ContentParams): boolean {
  return geometry.lanes.some((lane) => {
    const title = { ...lane, bottom: lane.top + LANE_TITLE_HEIGHT };
    return overlaps({ area, other: title });
  });
}

export interface SheetsParams {
  readonly levels: readonly LevelGeometry[];
  readonly format: SheetFormat;
}

/** As folhas da impressão, numeradas em sequência por todos os níveis; a parte do desenho sem nada não vira folha. */
export function sheetsOf({ levels, format }: SheetsParams): PrintSheet[] {
  const sheets: PrintSheet[] = [];
  for (const geometry of levels) {
    for (const area of levelAreas({ geometry, format })) {
      const blockIds = blocksIn({ geometry, area });
      const edgeIds = edgesIn({ geometry, area });
      const isBlank = blockIds.length === 0 && edgeIds.length === 0;
      if (isBlank && !hasLaneTitle({ geometry, area })) {
        continue;
      }
      sheets.push({
        number: sheets.length + 1,
        levelKey: geometry.key,
        area,
        blockIds,
        edgeIds,
      });
    }
  }
  return sheets;
}
