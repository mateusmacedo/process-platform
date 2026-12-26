import { kindOf, specOf } from './block-specs';
import {
  type Graph,
  type GraphEdge,
  type GraphNode,
  INPUT_HANDLE,
  OUTPUT_HANDLE,
} from './blocks';
import {
  type DataLinkProblem,
  dataLinkProblem,
  dataUseOf,
  flowEdges,
} from './data-links';
import { canFollow } from './event-gateway';
import { inputLimit, outputHandles } from './ports';

export interface ConnectionRequest {
  readonly source: string;
  readonly target: string;
  readonly sourceHandle?: string | null;
  readonly targetHandle?: string | null;
}

export type ConnectionProblem =
  | 'unknown-block'
  | 'self'
  | 'no-output'
  | 'unknown-output'
  | 'no-input'
  | 'unknown-input'
  | 'not-an-event'
  | 'output-taken'
  | 'input-taken'
  | DataLinkProblem;

export const CONNECTION_PROBLEM_TEXT: Readonly<
  Record<ConnectionProblem, string>
> = {
  'unknown-block': 'um dos blocos não existe mais.',
  self: 'o bloco não pode ligar a ele mesmo.',
  'no-output': 'o bloco de origem não tem saída.',
  'unknown-output': 'o ponto de saída não existe mais.',
  'no-input': 'o bloco de destino não aceita entrada.',
  'unknown-input': 'o ponto de chegada não é uma entrada do bloco de destino.',
  'not-an-event':
    'a Decisão por evento só leva a Aguardar evento, Temporizador e Receber mensagem.',
  duplicate: 'já existe a mesma conexão.',
  'output-taken': 'o ponto de saída já está ligado a outro bloco.',
  'input-taken':
    'o bloco de destino aceita uma só entrada; para reunir caminhos, use uma Convergência.',
  'data-end': 'o objeto de dados só se liga a atividades e a eventos.',
  'data-write-only':
    'este evento só grava dados; a linha sai dele e chega ao objeto.',
  'data-read-only':
    'este evento só lê dados; a linha sai do objeto e chega a ele.',
};

/** Ponto de saída da conexão; sem id, é a saída única. */
export function sourceHandleOf(edge: Pick<GraphEdge, 'sourceHandle'>): string {
  return edge.sourceHandle ?? OUTPUT_HANDLE;
}

export interface ConnectionProblemParams {
  readonly graph: Graph;
  readonly connection: ConnectionRequest;
  readonly ignoreEdgeId?: string;
}

interface FlowProblemParams extends ConnectionProblemParams {
  readonly source: GraphNode;
  readonly target: GraphNode;
}

function leadsToMany(node: GraphNode): boolean {
  return specOf(kindOf(node)).outputLimit === 'many';
}

/** Motivo para recusar uma ligação do fluxo; a de dados não ocupa a saída nem a entrada. */
function flowProblem(params: FlowProblemParams): ConnectionProblem | null {
  const { graph, connection, ignoreEdgeId, source, target } = params;
  if (specOf(kindOf(source)).output === 'none') {
    return 'no-output';
  }
  const handle = sourceHandleOf(connection);
  if (!outputHandles(source).includes(handle)) {
    return 'unknown-output';
  }
  const targetLimit = inputLimit(target);
  if (targetLimit === 'none') {
    return 'no-input';
  }
  const targetHandle = connection.targetHandle ?? INPUT_HANDLE;
  if (targetHandle !== INPUT_HANDLE) {
    return 'unknown-input';
  }
  if (!canFollow({ source: kindOf(source), target: kindOf(target) })) {
    return 'not-an-event';
  }

  const others = flowEdges(graph).filter((edge) => edge.id !== ignoreEdgeId);
  const sameOutput = others.filter(
    (edge) => edge.source === source.id && sourceHandleOf(edge) === handle,
  );
  if (sameOutput.some((edge) => edge.target === target.id)) {
    return 'duplicate';
  }
  if (sameOutput.length > 0 && !leadsToMany(source)) {
    return 'output-taken';
  }
  const targetTaken = others.some((edge) => edge.target === target.id);
  if (targetLimit === 'one' && targetTaken) {
    return 'input-taken';
  }
  return null;
}

/**
 * Motivo para recusar a conexão, ou `null` quando ela pode ser criada. `ignoreEdgeId` tira da conta a conexão que está
 * sendo reconectada ou validada, para ela não colidir com ela mesma.
 */
export function connectionProblem(
  params: ConnectionProblemParams,
): ConnectionProblem | null {
  const { graph, connection, ignoreEdgeId } = params;
  const source = graph.nodes.find((node) => node.id === connection.source);
  const target = graph.nodes.find((node) => node.id === connection.target);
  if (!source || !target) {
    return 'unknown-block';
  }
  if (source.id === target.id) {
    return 'self';
  }
  const use = dataUseOf({ source, target });
  if (use === undefined) {
    return flowProblem({ ...params, source, target });
  }
  const others = graph.edges.filter((edge) => edge.id !== ignoreEdgeId);
  return dataLinkProblem({ source, target, use, others });
}

export type HandleRole = 'source' | 'target';

/** Ligação como o arraste a vê: de onde ela saiu e onde o mouse está, em qualquer sentido. */
export interface DraggedConnection {
  readonly fromNodeId: string;
  readonly fromHandleId: string | null;
  readonly fromHandleRole: HandleRole;
  readonly toNodeId: string;
  readonly toHandleId: string | null;
}

/** A conexão que o arraste formaria: quem arrasta a partir de uma entrada liga no sentido contrário. */
export function draggedRequest(dragged: DraggedConnection): ConnectionRequest {
  if (dragged.fromHandleRole === 'source') {
    return {
      source: dragged.fromNodeId,
      sourceHandle: dragged.fromHandleId,
      target: dragged.toNodeId,
      targetHandle: dragged.toHandleId,
    };
  }
  return {
    source: dragged.toNodeId,
    sourceHandle: dragged.toHandleId,
    target: dragged.fromNodeId,
    targetHandle: dragged.fromHandleId,
  };
}

/** Frase que explica ao usuário por que a conexão não foi feita. */
export function refusalText(problem: ConnectionProblem): string {
  return `Conexão recusada: ${CONNECTION_PROBLEM_TEXT[problem]}`;
}
