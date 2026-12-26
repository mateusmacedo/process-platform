import { type NotationShape, notationOf } from './block-notation';
import { kindOf } from './block-specs';
import type { BlockKind, Point } from './blocks';
import { BLOCK_SIZE } from './geometry';
import { type OutputPort, outputPorts, type PortNode } from './ports';

/**
 * A figura com que o BPMN desenha o elemento: círculo no evento, losango no desvio, folha no objeto de dados e retângulo
 * nos demais.
 */
export type ElementFigure = 'circle' | 'diamond' | 'rectangle' | 'sheet';

const FIGURE_BY_SHAPE: Readonly<Record<NotationShape, ElementFigure>> = {
  'start-event': 'circle',
  'intermediate-event': 'circle',
  'boundary-event': 'circle',
  'end-event': 'circle',
  gateway: 'diamond',
  task: 'rectangle',
  subprocess: 'rectangle',
  'call-activity': 'rectangle',
  annotation: 'rectangle',
  'data-object': 'sheet',
};

/** A figura de um tipo de bloco. Sai da notação dele, para um tipo novo não precisar de outro cadastro. */
export function figureOf(kind: BlockKind): ElementFigure {
  return FIGURE_BY_SHAPE[notationOf(kind).shape];
}

export interface Size {
  readonly width: number;
  readonly height: number;
}

/** Um retângulo no canvas, a partir do canto de cima à esquerda. */
export type Box = Point & Size;

/** O diâmetro de todo evento. */
export const EVENT_SIZE = 40;

/** A diagonal do losango com poucas saídas. */
export const GATEWAY_SIZE = 56;

/** Quanto o losango cresce por saída. Nos lados dele, é também a distância de um nome de saída ao seguinte. */
export const OUTPUT_STEP = 16;

const CIRCLE_SIZE: Size = { width: EVENT_SIZE, height: EVENT_SIZE };

/** A folha do objeto de dados: três quartos da altura, a proporção com que o CSS a desenha. */
const SHEET_SIZE: Size = { width: 36, height: 48 };

/** A caixa que o bloco ocupa no canvas: a nominal ou, no Evento de borda, que fica preso à etapa, a do círculo. */
export function nominalSize(node: PortNode): Size {
  return kindOf(node) === 'exception' ? CIRCLE_SIZE : BLOCK_SIZE;
}

/** O tamanho da forma desenhada. O da atividade é o mínimo, porque ela cresce com o texto. */
export function shapeSize(node: PortNode): Size {
  const figure = figureOf(kindOf(node));
  if (figure === 'circle') {
    return CIRCLE_SIZE;
  }
  if (figure === 'rectangle') {
    return BLOCK_SIZE;
  }
  if (figure === 'sheet') {
    return SHEET_SIZE;
  }
  const diagonal = Math.max(
    GATEWAY_SIZE,
    outputPorts(node).length * OUTPUT_STEP,
  );
  return { width: diagonal, height: diagonal };
}

export interface ShapeBoxParams {
  readonly node: PortNode;
  /** A caixa do bloco no canvas. */
  readonly box: Box;
}

/**
 * Onde a forma está no canvas: no centro da caixa do bloco e, na atividade, a caixa inteira.
 *
 * WHY: os desenhos gravados guardam o canto da caixa; com a forma no centro dela, nenhuma posição precisa mudar.
 */
export function shapeBox({ node, box }: ShapeBoxParams): Box {
  if (figureOf(kindOf(node)) === 'rectangle') {
    return box;
  }
  const { width, height } = shapeSize(node);
  return {
    x: box.x + (box.width - width) / 2,
    y: box.y + (box.height - height) / 2,
    width,
    height,
  };
}

/** De que lado do ponto de saída o nome dela fica. */
export type NameSide = 'left' | 'right' | 'below';

/** O lugar de uma saída na borda da forma, em fração da largura e da altura dela, e o lado do nome. */
export interface OutputPlace extends Point {
  readonly nameSide: NameSide;
}

/** O meio da largura da forma. */
const CENTER = 0.5;

interface BorderSpotParams {
  readonly figure: ElementFigure;
  /** Fração da largura da forma. */
  readonly x: number;
}

/** A altura da borda de baixo da forma naquele ponto da largura, em fração da altura dela. */
function lowerBorder({ figure, x }: BorderSpotParams): number {
  const fromCenter = Math.abs(x - CENTER);
  if (figure === 'circle') {
    return CENTER + Math.sqrt(CENTER ** 2 - fromCenter ** 2);
  }
  return figure === 'diamond' ? 1 - fromCenter : 1;
}

function nameSideAt({ figure, x }: BorderSpotParams): NameSide {
  if (figure === 'rectangle' || x === CENTER) {
    return 'below';
  }
  return x < CENTER ? 'left' : 'right';
}

/** Uma saída do bloco com o lugar dela na forma. */
export interface PlacedOutput {
  readonly port: OutputPort;
  readonly place: OutputPlace;
}

/** As saídas do bloco, na ordem da tela, distribuídas com espaços iguais pela borda de baixo da forma. */
export function placedOutputs(node: PortNode): PlacedOutput[] {
  const figure = figureOf(kindOf(node));
  const ports = outputPorts(node);
  return ports.map((port, index) => {
    const x = (index + CENTER) / ports.length;
    const y = lowerBorder({ figure, x });
    return { port, place: { x, y, nameSide: nameSideAt({ figure, x }) } };
  });
}
