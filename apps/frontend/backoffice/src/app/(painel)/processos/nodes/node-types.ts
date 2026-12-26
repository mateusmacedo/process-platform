import type { NodeTypes } from '@xyflow/react';

import type { BlockKind } from '../model/blocks';
import { AnnotationNode } from './annotation-node';
import { BlockNode } from './block-node';
import { DataObjectNode } from './data-object-node';
import { EventNode } from './event-node';
import { GatewayNode } from './gateway-node';

// NOTE: fora de componente de propósito; um objeto novo a cada render faz o React Flow remontar todos os blocos.
export const nodeTypes: NodeTypes = {
  start: EventNode,
  task: BlockNode,
  'human-task': BlockNode,
  approval: BlockNode,
  'automated-task': BlockNode,
  'script-task': BlockNode,
  'for-each': BlockNode,
  'send-message': BlockNode,
  'receive-task': BlockNode,
  'wait-event': EventNode,
  timer: EventNode,
  'throw-event': EventNode,
  decision: GatewayNode,
  'event-gateway': GatewayNode,
  merge: GatewayNode,
  'inclusive-split': GatewayNode,
  'inclusive-join': GatewayNode,
  'parallel-split': GatewayNode,
  'parallel-join': GatewayNode,
  loop: GatewayNode,
  exception: EventNode,
  subprocess: BlockNode,
  end: EventNode,
  annotation: AnnotationNode,
  'data-object': DataObjectNode,
} satisfies Record<BlockKind, NodeTypes[string]>;
