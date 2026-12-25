import type { NodeProps } from '@xyflow/react';

import { kindOf } from '../model/block-specs';
import type { BlockKind } from '../model/blocks';
import type { PortNode } from '../model/ports';
import type { ProcessNode } from '../process-graph';
import { BlockBody } from './block-body';
import { ElementShape } from './element-shape';

const JOINS = new Set<BlockKind>(['merge', 'inclusive-join', 'parallel-join']);

/**
 * Decisões, aberturas, Laço e as reuniões delas: o losango do BPMN com o marcador do tipo dentro, o nome ao lado e a
 * mesma linha simples em todos; nas reuniões, só o fundo do losango muda.
 */
export function GatewayNode({ id, type, data }: NodeProps<ProcessNode>) {
  const kind = kindOf({ type });
  const node: PortNode = { type: kind, data };
  const role = JOINS.has(kind) ? 'join' : 'split';

  return (
    <ElementShape
      id={id}
      node={node}
      className={`process-gateway process-gateway--${role}`}
    >
      <BlockBody node={node} />
    </ElementShape>
  );
}
