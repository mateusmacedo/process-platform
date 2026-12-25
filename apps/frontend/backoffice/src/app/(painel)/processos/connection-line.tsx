import { type ConnectionLineComponentProps, useViewport } from '@xyflow/react';
import { useId } from 'react';

import { useCanvasActions } from './canvas-actions';
import { type EndSpot, endSpot, looseEndAnchor } from './edges/anchored-ends';
import { useReconnectingEdge } from './edges/reconnecting-edge-context';
import { type LineBetweenParams, lineBetween } from './edges/use-edge-line';

/** Distância entre a ponta da linha e o texto da recusa, para ele não cobrir o ponto de chegada. */
const REASON_OFFSET = 14;

interface ArrowHeadProps {
  readonly id: string;
  readonly status: string;
}

/**
 * Ponta cheia da linha, na forma e na proporção da seta que o React Flow põe nas conexões prontas. WHY: a dele só existe
 * na página quando alguma conexão pronta a usa, e tem uma cor só.
 */
function ArrowHead({ id, status }: Readonly<ArrowHeadProps>) {
  return (
    <defs>
      <marker
        id={id}
        viewBox="-10 -10 20 20"
        markerWidth={12.5}
        markerHeight={12.5}
        refX={0}
        refY={0}
        orient="auto"
      >
        <path
          className={`process-connection-arrow process-connection-arrow--${status}`}
          d="M -5 -4 L 0 0 L -5 4 Z"
        />
      </marker>
    </defs>
  );
}

/**
 * De onde a linha arrastada sai e onde ela termina: a ponta parada fica no lugar em que já estava presa, e a solta gruda
 * na borda que a aceita, no lugar em que vai ficar.
 */
function useDraggedLine(
  props: Readonly<ConnectionLineComponentProps>,
): LineBetweenParams {
  const { fromNode, fromHandle, toNode, toHandle, pointer } = props;
  const viewport = useViewport();
  const reconnecting = useReconnectingEdge();
  const source: EndSpot = endSpot({
    block: fromNode,
    anchor: reconnecting?.data?.anchors?.[fromHandle.type],
    handle: { x: props.fromX, y: props.fromY, position: props.fromPosition },
  });
  const accepts = props.connectionStatus === 'valid';
  const target: EndSpot = endSpot({
    block: toNode,
    anchor: accepts
      ? looseEndAnchor({ block: toNode, handle: toHandle, pointer, viewport })
      : undefined,
    handle: { x: props.toX, y: props.toY, position: props.toPosition },
  });
  return { source, target };
}

/**
 * Linha da conexão sendo arrastada, sempre contínua e com seta: verde sobre um ponto ou uma borda que aceita, vermelha e
 * mais grossa sobre um que recusa, e com o motivo da recusa escrito ao lado da ponta.
 */
export function ProcessConnectionLine(
  props: Readonly<ConnectionLineComponentProps>,
) {
  const { connectionStatus, fromNode, fromHandle, toNode, toHandle } = props;
  const { explainConnection } = useCanvasActions();
  const arrowId = useId();
  const status = connectionStatus ?? 'idle';
  const { path, target } = lineBetween(useDraggedLine(props));
  const reason =
    connectionStatus === 'invalid' && toNode && toHandle
      ? explainConnection({
          fromNodeId: fromNode.id,
          fromHandleId: fromHandle.id ?? null,
          fromHandleRole: fromHandle.type,
          toNodeId: toNode.id,
          toHandleId: toHandle.id ?? null,
        })
      : null;
  return (
    <g>
      <path
        className={`process-connection-line process-connection-line--${status}`}
        d={path}
        fill="none"
        markerEnd={`url('#${arrowId}')`}
      />
      <ArrowHead id={arrowId} status={status} />
      {reason ? (
        <text
          className="process-connection-reason"
          x={target.x + REASON_OFFSET}
          y={target.y - REASON_OFFSET}
        >
          {reason}
        </text>
      ) : null}
    </g>
  );
}
