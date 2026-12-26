import { kindOf } from './block-specs';
import type { Graph, GraphNode } from './blocks';
import type { Declarations } from './declarations';
import { findOperation } from './interfaces';
import { operationInForce } from './operation-in-force';

const NO_ERRORS: ReadonlySet<string> = new Set();

export interface OperationErrorsParams {
  readonly node: GraphNode;
  readonly graph: Graph;
  readonly declarations: Declarations;
}

/**
 * Os ids dos erros que a operação da atividade de uma borda pode dar; vazio na atividade sem operação declarada e no
 * bloco que não é borda.
 *
 * NOTE: as operações das interfaces embutidas dizem os códigos de falha, e não os erros declarados no processo.
 */
export function operationErrorRefs({
  node,
  graph,
  declarations,
}: OperationErrorsParams): ReadonlySet<string> {
  if (kindOf(node) !== 'exception') {
    return NO_ERRORS;
  }
  const activity = graph.nodes.find(({ id }) => id === node.parentId);
  const inForce = activity && operationInForce(activity);
  if (inForce === undefined) {
    return NO_ERRORS;
  }
  const found = findOperation({ declarations, id: inForce.operationRef });
  return new Set(found?.operation.errorRefs);
}
