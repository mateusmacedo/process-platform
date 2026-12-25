import type { NodeProps } from '@xyflow/react';

import { useElementIssues } from '../issues-context';
import { kindOf } from '../model/block-specs';
import type { BlockKind } from '../model/blocks';
import type { PortNode } from '../model/ports';
import type { ProcessNode } from '../process-graph';
import { BlockBody } from './block-body';
import { BlockPorts } from './block-node';
import { blockClassName, IssueMarker } from './issue-marker';

const JOINS = new Set<BlockKind>(['merge', 'inclusive-join', 'parallel-join']);

/**
 * Decisões, aberturas, Laço e as reuniões delas: losango com o marcador do tipo e a mesma linha simples em todos; nas
 * reuniões, só o fundo do losango muda.
 */
export function GatewayNode({ id, type, data }: NodeProps<ProcessNode>) {
  const kind = kindOf({ type });
  const issues = useElementIssues(id);
  const node: PortNode = { type: kind, data };
  const shape = JOINS.has(kind)
    ? 'process-gateway--join'
    : 'process-gateway--split';

  return (
    <div
      className={`${blockClassName({ kind, issues })} process-gateway ${shape}`}
    >
      <BlockBody node={node} />
      <IssueMarker issues={issues} />
      <BlockPorts id={id} node={node} />
    </div>
  );
}
