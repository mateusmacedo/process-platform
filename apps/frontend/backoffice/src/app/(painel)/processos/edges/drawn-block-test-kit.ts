import type { InternalNode } from '@xyflow/react';

import type { ProcessNode } from '../process-graph';

export interface DrawnBlockParams {
  readonly id: string;
  readonly type?: string;
  readonly x: number;
  readonly y: number;
  /** Sem o tamanho, o bloco é o que o React Flow ainda não mediu. */
  readonly width?: number;
  readonly height?: number;
}

/** Um bloco como o React Flow o guarda depois de desenhar, só com o que o editor lê dele. */
export function drawnBlock({
  id,
  type = 'task',
  x,
  y,
  width,
  height,
}: DrawnBlockParams): InternalNode<ProcessNode> {
  const block = {
    id,
    type,
    position: { x, y },
    data: { label: id },
    measured: { width, height },
    internals: { positionAbsolute: { x, y } },
  };
  return block as unknown as InternalNode<ProcessNode>;
}
