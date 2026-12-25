import {
  type ConnectionLineComponentProps,
  getSmoothStepPath,
} from '@xyflow/react';
import { useId } from 'react';

import { useCanvasActions } from './canvas-actions';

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
 * Linha da conexão sendo arrastada, sempre contínua e com seta: verde sobre um ponto que aceita, vermelha e mais grossa
 * sobre um que recusa, e com o motivo da recusa escrito ao lado da ponta.
 */
export function ProcessConnectionLine({
  fromX,
  fromY,
  fromPosition,
  toX,
  toY,
  toPosition,
  connectionStatus,
  fromNode,
  fromHandle,
  toNode,
  toHandle,
}: Readonly<ConnectionLineComponentProps>) {
  const { explainConnection } = useCanvasActions();
  const arrowId = useId();
  const status = connectionStatus ?? 'idle';
  const [path] = getSmoothStepPath({
    sourceX: fromX,
    sourceY: fromY,
    sourcePosition: fromPosition,
    targetX: toX,
    targetY: toY,
    targetPosition: toPosition,
  });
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
          x={toX + REASON_OFFSET}
          y={toY - REASON_OFFSET}
        >
          {reason}
        </text>
      ) : null}
    </g>
  );
}
