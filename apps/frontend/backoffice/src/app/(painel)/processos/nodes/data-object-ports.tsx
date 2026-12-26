import { Handle, Position } from '@xyflow/react';

import { blockName } from '../model/block-specs';
import { INPUT_HANDLE, OUTPUT_HANDLE } from '../model/blocks';
import { BorderZones, type BorderZonesProps } from './border-zones';

/** Os pontos do objeto de dados: em cima chega a linha de quem o grava, e de baixo sai a de quem o lê. */
export function DataObjectPorts({ id, node }: Readonly<BorderZonesProps>) {
  const name = blockName(node);
  return (
    <>
      <Handle
        type="target"
        position={Position.Top}
        id={INPUT_HANDLE}
        aria-label={`Ponto de gravação de ${name}`}
      />
      <Handle
        type="source"
        position={Position.Bottom}
        id={OUTPUT_HANDLE}
        aria-label={`Ponto de leitura de ${name}`}
      />
      <BorderZones id={id} node={node} />
    </>
  );
}
