import {
  type EdgeProps,
  getSmoothStepPath,
  type InternalNode,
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

/** A linha no canvas, com a camada em que ela é desenhada. */
export interface LayeredEdgeLine extends EdgeLine {
  readonly layer: number;
}

interface EdgeLayerParams {
  readonly selected: boolean | undefined;
  readonly source: InternalNode<ProcessNode> | undefined;
  readonly target: InternalNode<ProcessNode> | undefined;
}

/** Quanto a biblioteca sobe a conexão selecionada (`elevateEdgesOnSelect`). */
const SELECTED_EDGE_LAYER = 1000;

function selectedBlockLayer(
  block: InternalNode<ProcessNode> | undefined,
): number {
  return block?.selected ? block.internals.z : 0;
}

/**
 * A camada em que a biblioteca desenha a conexão: a selecionada e a que toca o bloco selecionado sobem.
 *
 * WHY: o rótulo é desenhado fora da linha e fica na camada de baixo; sem a mesma camada, a área de clique da linha que
 * subiu cobre o botão de inserir bloco, e o traço passa por cima do texto.
 */
function edgeLayer({ selected, source, target }: EdgeLayerParams): number {
  const ownLayer = selected ? SELECTED_EDGE_LAYER : 0;
  return (
    ownLayer + Math.max(selectedBlockLayer(source), selectedBlockLayer(target))
  );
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
export function useEdgeLine(props: EdgeProps<ProcessEdge>): LayeredEdgeLine {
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
  return {
    ...lineBetween({ source, target }),
    layer: edgeLayer({
      selected: props.selected,
      source: sourceBlock,
      target: targetBlock,
    }),
  };
}
