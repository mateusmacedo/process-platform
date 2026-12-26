import {
  type HandleBounds,
  type InternalNode,
  Position,
  type Viewport,
} from '@xyflow/react';

import { kindOf } from '../model/block-specs';
import type { BlockData, Point } from '../model/blocks';
import type { AnchorSide, EdgeAnchor } from '../model/edge-anchors';
import type { PortNode } from '../model/ports';
import { shapeBox } from '../model/shape-geometry';
import {
  anchorPoint,
  type BlockBorder,
  droppedAnchor,
  outlineOf,
} from './anchor-point';

/** O que o cálculo da borda lê de um bloco do canvas. */
export type DrawnBlock = Pick<
  InternalNode,
  'type' | 'data' | 'measured' | 'internals'
>;

/** Onde uma ponta da linha está e para que lado ela sai do bloco. */
export interface EndSpot extends Point {
  readonly position: Position;
}

export const SIDE_POSITION: Readonly<Record<AnchorSide, Position>> = {
  top: Position.Top,
  right: Position.Right,
  bottom: Position.Bottom,
  left: Position.Left,
};

/** A borda da forma do bloco no canvas; `null` antes de o React Flow medir o bloco. */
export function borderOf(block: DrawnBlock): BlockBorder | null {
  const { width, height } = block.measured;
  if (width === undefined || height === undefined) {
    return null;
  }
  const { x, y } = block.internals.positionAbsolute;
  const node: PortNode = {
    type: block.type,
    data: block.data as BlockData,
  };
  return {
    box: shapeBox({ node, box: { x, y, width, height } }),
    outline: outlineOf(kindOf(node)),
  };
}

export interface EndSpotParams {
  readonly block: DrawnBlock | null | undefined;
  readonly anchor: EdgeAnchor | undefined;
  /** O ponto de ligação do bloco, que vale para a ponta sem âncora. */
  readonly handle: EndSpot;
}

/** Onde a linha toca o bloco: no lugar em que a ponta foi presa ou, sem âncora, no ponto de ligação. */
export function endSpot({ block, anchor, handle }: EndSpotParams): EndSpot {
  if (!block || anchor === undefined) {
    return handle;
  }
  const border = borderOf(block);
  if (border === null) {
    return handle;
  }
  const { x, y } = anchorPoint({ ...border, anchor });
  return { x, y, position: SIDE_POSITION[anchor.side] };
}

export interface PointerParams {
  /** O ponteiro como o React Flow o guarda: em pixels da tela, a partir do canto do canvas. */
  readonly pointer: Point;
  readonly viewport: Viewport;
}

/** O ponteiro nas coordenadas do canvas, sem a grade: a borda aceita a ponta em qualquer lugar. */
function pointerOnCanvas({ pointer, viewport }: PointerParams): Point {
  return {
    x: (pointer.x - viewport.x) / viewport.zoom,
    y: (pointer.y - viewport.y) / viewport.zoom,
  };
}

export interface LooseEndParams extends PointerParams {
  /** O bloco e o ponto de ligação dele que recebem a ponta. */
  readonly block: DrawnBlock | null;
  readonly handle: Pick<HandleBounds, 'x' | 'y'> | null;
}

/** O lugar da borda sob a ponta que está sendo arrastada; `undefined` fora dela ou no ponto de ligação. */
export function looseEndAnchor(params: LooseEndParams): EdgeAnchor | undefined {
  const { block, handle, pointer, viewport } = params;
  if (block === null || handle === null) {
    return undefined;
  }
  const border = borderOf(block);
  if (border === null) {
    return undefined;
  }
  const point = pointerOnCanvas({ pointer, viewport });
  return droppedAnchor({ ...border, point, handle });
}
