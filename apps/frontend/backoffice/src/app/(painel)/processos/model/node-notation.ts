import { type BlockNotation, notationOf } from './block-notation';
import { kindOf } from './block-specs';
import type { BlockData, GraphNode } from './blocks';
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

/** A notação de um bloco do canvas: a do tipo, ajustada pelo gatilho, pelas definições ou pelo processo chamado. */
export function nodeNotation(
  node: Pick<GraphNode, 'type' | 'data'>,
  declarations: Declarations = EMPTY_DECLARATIONS,
): BlockNotation {
  const kind = kindOf(node);
  if (kind === 'subprocess') {
    return subprocessNotation(node.data);
  }
  return eventNotation({ kind, data: node.data, declarations });
}
