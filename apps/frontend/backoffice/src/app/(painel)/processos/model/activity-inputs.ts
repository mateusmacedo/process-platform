import type {
  BlockData,
  DataMapping,
  Graph,
  GraphEdge,
  GraphNode,
} from './blocks';
import { updateBlockData } from './editing';
import { chosenOperation, operationOrigin } from './operation-refs';

export interface InputExpressionParams {
  readonly data: BlockData;
  /** O nome do campo no esquema da entrada da atividade. */
  readonly key: string;
}

/** A expressão gravada para o campo da entrada da atividade; vazia quando o campo ainda não tem expressão. */
export function inputExpression(params: InputExpressionParams): string {
  const { data, key } = params;
  const mapping = data.inputMappings?.find(
    (candidate) => candidate.key === key,
  );
  return mapping?.expression ?? '';
}

interface MappingsChange {
  readonly current: readonly DataMapping[];
  readonly key: string;
  readonly expression: string;
  readonly createId: () => string;
}

/** A lista nova, ou `null` quando nada muda: a expressão em branco tira a entrada, e a escrita cria ou troca. */
function changedMappings(
  change: MappingsChange,
): readonly DataMapping[] | null {
  const { current, key, expression, createId } = change;
  const blank = expression.trim() === '';
  const existing = current.find((mapping) => mapping.key === key);
  if (existing === undefined) {
    return blank ? null : [...current, { id: createId(), key, expression }];
  }
  if (blank) {
    return current.filter((mapping) => mapping !== existing);
  }
  if (existing.expression === expression) {
    return null;
  }
  return current.map((mapping) =>
    mapping === existing ? { ...mapping, expression } : mapping,
  );
}

export interface SetActivityInputParams<
  N extends GraphNode,
  E extends GraphEdge,
> {
  readonly graph: Graph<N, E>;
  readonly nodeId: string;
  /** O nome do campo no esquema da entrada da atividade. */
  readonly key: string;
  readonly expression: string;
  readonly createId: () => string;
}

/**
 * Grava a expressão de um campo da entrada da atividade. A expressão em branco tira o campo da lista, e a lista vazia
 * fica sem valor: o documento só lista os campos que têm expressão.
 */
export function setActivityInput<N extends GraphNode, E extends GraphEdge>(
  params: SetActivityInputParams<N, E>,
): Graph<N, E> {
  const { graph, nodeId, key, expression, createId } = params;
  const node = graph.nodes.find((candidate) => candidate.id === nodeId);
  if (node === undefined) {
    return graph;
  }
  const mappings = changedMappings({
    current: node.data.inputMappings ?? [],
    key,
    expression,
    createId,
  });
  if (mappings === null) {
    return graph;
  }
  const inputMappings = mappings.length > 0 ? mappings : undefined;
  return updateBlockData({ graph, nodeId, patch: { inputMappings } });
}

export interface ActivityChangeParams {
  readonly data: BlockData;
  /** A atividade escolhida, `<nome>.v<versão>`. */
  readonly activityType: string;
  /** Se a conexão do bloco serve à atividade escolhida (o mesmo tipo de conexão). */
  readonly keepConnection: boolean;
  /** Os nomes dos campos da entrada da atividade escolhida. */
  readonly inputKeys: ReadonlySet<string>;
}

/**
 * O que muda no bloco ao trocar de atividade: a conexão fica só se servir à nova, as expressões ficam só nos campos que
 * a nova também tem, e a operação escolhida no catálogo passa a ser a da nova.
 */
export function activityChange(
  params: ActivityChangeParams,
): Partial<BlockData> {
  const { data, activityType, keepConnection, inputKeys } = params;
  const kept = (data.inputMappings ?? []).filter((mapping) =>
    inputKeys.has(mapping.key),
  );
  const chosen = chosenOperation(data);
  const followsActivity =
    chosen !== undefined && operationOrigin(chosen) === 'catalog';
  return {
    ...(followsActivity ? { operationRef: activityType } : {}),
    activityType,
    connectionId: keepConnection ? data.connectionId : undefined,
    inputMappings: kept.length > 0 ? kept : undefined,
  };
}
