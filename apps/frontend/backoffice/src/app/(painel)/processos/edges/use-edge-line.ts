import {
  type EdgeProps,
  getSmoothStepPath,
  useInternalNode,
} from '@xyflow/react';

import type { Point } from '../model/blocks';
import type { ProcessEdge, ProcessNode } from '../process-graph';
import { type EndSpot, endSpot } from './anchored-ends';
import { facingAnchors } from './facing-anchors';

/** O traço de uma conexão, com o lugar das pontas e o do rótulo. */
export interface EdgeLine {
  readonly path: string;
  readonly source: EndSpot;
  readonly target: EndSpot;
  readonly label: Point;
}

export interface LineBetweenParams {
  readonly source: EndSpot;
  readonly target: EndSpot;
}

/** A linha em degraus entre as duas pontas. */
export function lineBetween({ source, target }: LineBetweenParams): EdgeLine {
  const [path, x, y] = getSmoothStepPath({
    sourceX: source.x,
    sourceY: source.y,
    sourcePosition: source.position,
    targetX: target.x,
    targetY: target.y,
    targetPosition: target.position,
  });
  return { path, source, target, label: { x, y } };
}

/**
 * O traço da conexão no editor e no diagrama da execução: cada ponta no lugar em que foi presa. Na ligação de dados, a
 * ponta sem lugar escolhido fica de frente para a outra.
 */
export function useEdgeLine(props: EdgeProps<ProcessEdge>): EdgeLine {
  const sourceBlock = useInternalNode<ProcessNode>(props.source);
  const targetBlock = useInternalNode<ProcessNode>(props.target);
  const anchors = {
    ...facingAnchors({ source: sourceBlock, target: targetBlock }),
    ...props.data?.anchors,
  };
  const source = endSpot({
    block: sourceBlock,
    anchor: anchors?.source,
    handle: {
      x: props.sourceX,
      y: props.sourceY,
      position: props.sourcePosition,
    },
  });
  const target = endSpot({
    block: targetBlock,
    anchor: anchors?.target,
    handle: {
      x: props.targetX,
      y: props.targetY,
      position: props.targetPosition,
    },
  });
  return lineBetween({ source, target });
}
