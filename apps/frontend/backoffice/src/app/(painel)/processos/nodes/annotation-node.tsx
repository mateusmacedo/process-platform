import type { NodeProps } from '@xyflow/react';

import { BlockSymbol } from '../block-symbol';
import { nodeNotation } from '../model/block-notation';
import type { ProcessNode } from '../process-graph';

/** Anotação: nota livre no canvas, sem pontos de conexão, com o colchete da notação à esquerda. */
export function AnnotationNode({ data }: NodeProps<ProcessNode>) {
  return (
    <div className="process-annotation">
      <BlockSymbol notation={nodeNotation({ type: 'annotation', data })} />
      {data.label.trim() || 'Anotação vazia'}
    </div>
  );
}
