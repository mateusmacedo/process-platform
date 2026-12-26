import { type BlockNotation, notationOf } from './block-notation';
import { kindOf } from './block-specs';
import type { BlockData, GraphNode } from './blocks';
import { type DataObjectParams, isDataList } from './data-lists';
import { type Declarations, EMPTY_DECLARATIONS } from './declarations';
import { eventNotation } from './event-notation';

function subprocessNotation(data: BlockData): BlockNotation {
  const subprocess = notationOf('subprocess');
  if (data.called === undefined) {
    return subprocess;
  }
  return {
    ...subprocess,
    shape: 'call-activity',
    bpmnName: 'Atividade de chamada',
  };
}

/** O objeto de dados que é uma lista leva as três barras, como a coleção do BPMN. */
function dataObjectNotation(params: DataObjectParams): BlockNotation {
  const object = notationOf('data-object');
  return isDataList(params) ? { ...object, marker: 'multi-instance' } : object;
}

/**
 * A notação de um bloco do canvas: a do tipo, ajustada pelo gatilho, pelas definições, pelo processo chamado ou pela
 * marca de lista.
 */
export function nodeNotation(
  node: Pick<GraphNode, 'type' | 'data'>,
  declarations: Declarations = EMPTY_DECLARATIONS,
): BlockNotation {
  const kind = kindOf(node);
  if (kind === 'subprocess') {
    return subprocessNotation(node.data);
  }
  if (kind === 'data-object') {
    return dataObjectNotation({ data: node.data, declarations });
  }
  return eventNotation({ kind, data: node.data, declarations });
}
