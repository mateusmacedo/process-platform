import { fieldKey } from '@/shared/process/fields';
import { type OfferedType, stepKeys } from '../../model/data-catalog';
import { readField } from './materialize-fields';
import { type Assembly, findNode } from './materialize-state';
import { findOffered } from './offered-data';

export interface DataCitation {
  readonly assembly: Assembly;
  /** O bloco como a proposta o cita. */
  readonly nodeId: string;
  /** A chave do dado ou o id do campo. */
  readonly dataKey: string;
}

export interface ReadData {
  readonly stepKey: string;
  readonly name: string;
  /** Ausente quando o bloco não diz o tipo do dado. */
  readonly type?: OfferedType;
}

/** O dado citado, com os nomes que as expressões usam; `undefined` quando o bloco não oferece dado nenhum. */
export function readData({
  assembly,
  nodeId,
  dataKey,
}: DataCitation): ReadData | undefined {
  const source = findNode({ assembly, nodeId });
  if (source === undefined) {
    return undefined;
  }
  const graph = { nodes: assembly.nodes, edges: assembly.edges };
  const field = readField({ assembly, node: source, nodeId, dataKey });
  if (field !== undefined) {
    const stepKey = stepKeys(graph).get(source.id);
    return stepKey === undefined
      ? undefined
      : { stepKey, name: fieldKey(field), type: field.type };
  }
  const offered = findOffered({
    ...assembly.sources,
    graph,
    nodeId: source.id,
    dataKey,
  });
  const stepKey = offered?.step.key ?? stepKeys(graph).get(source.id);
  return stepKey === undefined
    ? undefined
    : {
        stepKey,
        name: offered?.data?.key ?? dataKey,
        type: offered?.data?.type,
      };
}
