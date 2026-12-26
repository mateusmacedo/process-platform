import type { NodeProps } from '@xyflow/react';

import { useDeclarations } from '../declarations-context';
import type { PortNode } from '../model/ports';
import type { ProcessNode } from '../process-graph';
import { BlockBody } from './block-body';
import { ElementShape } from './element-shape';

/**
 * Objeto de dados: a folha com o canto dobrado do BPMN, com as três barras quando é uma lista, e ao lado o nome e o item
 * de dados que ele representa.
 */
export function DataObjectNode({ id, data }: NodeProps<ProcessNode>) {
  const declarations = useDeclarations();
  const node: PortNode = { type: 'data-object', data };
  return (
    <ElementShape
      id={id}
      node={node}
      className="process-data-object"
      declarations={declarations}
    >
      <BlockBody node={node}>
        {data.itemRef ? (
          <span className="process-block__description">{data.itemRef}</span>
        ) : null}
      </BlockBody>
    </ElementShape>
  );
}
