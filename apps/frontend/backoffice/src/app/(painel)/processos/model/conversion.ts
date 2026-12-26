import { acceptsExceptions, kindOf, specOf } from './block-specs';
import type {
  BlockData,
  BlockKind,
  Graph,
  GraphEdge,
  GraphNode,
} from './blocks';
import { sourceHandleOf } from './connections';
import { outputHandles } from './ports';

/** Campo de dados próprio de algum tipo; título e raia valem para todos e não entram aqui. */
export type BlockField = Exclude<keyof BlockData, 'label' | 'laneId'>;

/** Campos que cada tipo usa, na ordem do painel. */
export const FIELDS_BY_KIND: Readonly<
  Record<BlockKind, readonly BlockField[]>
> = {
  start: [
    'trigger',
    'schedule',
    'triggerMessage',
    'eventDefinitions',
    'eventDefinitionRefs',
    'eventOutputs',
  ],
  task: ['description', 'key', 'milestone', 'fields'],
  'human-task': [
    'description',
    'key',
    'role',
    'assignee',
    'candidates',
    'instructions',
    'expectedResult',
    'dueIn',
    'onExpiry',
    'expiryAssignee',
    'milestone',
    'fields',
    'compensation',
    'compensationAssignee',
    'subject',
    'priority',
    'repetition',
  ],
  approval: [
    'description',
    'key',
    'role',
    'assignee',
    'candidates',
    'instructions',
    'dueIn',
    'onExpiry',
    'expiryAssignee',
    'milestone',
    'fields',
    'compensation',
    'compensationAssignee',
    'subject',
    'priority',
    'repetition',
  ],
  'automated-task': [
    'description',
    'key',
    'operationRef',
    'activityType',
    'connectionId',
    'inputMappings',
    'system',
    'operation',
    'inputs',
    'outputs',
    'milestone',
    'compensation',
    'compensationAssignee',
  ],
  'script-task': [
    'description',
    'key',
    'scriptFormat',
    'script',
    'fields',
    'milestone',
  ],
  'for-each': ['description', 'key', 'source', 'maxConcurrency', 'fields'],
  'send-message': [
    'description',
    'key',
    'messageRef',
    'operationRef',
    'activityType',
    'connectionId',
    'inputMappings',
    'recipient',
    'channel',
    'content',
    'milestone',
    'compensation',
    'compensationAssignee',
  ],
  'receive-task': [
    'description',
    'messageRef',
    'operationRef',
    'outputKey',
    'milestone',
  ],
  'wait-event': [
    'description',
    'key',
    'eventName',
    'deadline',
    'eventDefinitions',
    'eventDefinitionRefs',
    'eventOutputs',
    'milestone',
  ],
  'throw-event': [
    'description',
    'eventDefinitions',
    'eventDefinitionRefs',
    'eventInputs',
    'milestone',
  ],
  timer: [
    'description',
    'timerMode',
    'duration',
    'until',
    'eventDefinitions',
    'eventDefinitionRefs',
    'milestone',
  ],
  decision: ['description', 'key', 'automatic', 'branches', 'defaultBranchId'],
  'event-gateway': ['description'],
  merge: ['description'],
  'inclusive-split': [
    'description',
    'key',
    'automatic',
    'branches',
    'defaultBranchId',
  ],
  'inclusive-join': ['description', 'pairId'],
  'parallel-split': ['description', 'branches'],
  'parallel-join': ['description', 'pairId'],
  loop: ['description', 'maxPasses'],
  exception: [
    'exceptionTrigger',
    'timeout',
    'interrupting',
    'eventDefinitions',
    'eventDefinitionRefs',
    'eventOutputs',
  ],
  subprocess: [
    'description',
    'key',
    'goal',
    'inputs',
    'outputs',
    'dataInputs',
    'dataOutputs',
    'process',
    'called',
    'cancelPropagation',
    'milestone',
  ],
  end: [
    'outcome',
    'outcomeLabel',
    'eventDefinitions',
    'eventDefinitionRefs',
    'eventInputs',
    'milestone',
  ],
  annotation: [],
  'data-object': ['description', 'collection', 'itemRef'],
};

export const FIELD_LABEL: Readonly<Record<BlockField, string>> = {
  description: 'Descrição',
  branches: 'Ramos',
  defaultBranchId: 'Caminho padrão',
  trigger: 'Gatilho',
  schedule: 'Agendamento',
  triggerMessage: 'Mensagem que inicia',
  role: 'Papel responsável',
  assignee: 'Responsável',
  candidates: 'Candidatos',
  instructions: 'Instruções',
  expectedResult: 'Resultado esperado',
  dueIn: 'Prazo de atendimento',
  onExpiry: 'Quando o prazo vencer',
  expiryAssignee: 'Responsável da reatribuição',
  compensation: 'Como desfazer esta etapa se o processo for cancelado',
  compensationAssignee: 'Quem desfaz',
  system: 'Sistema',
  operation: 'Operação',
  inputs: 'Entradas',
  outputs: 'Saídas esperadas',
  recipient: 'Destinatário',
  channel: 'Canal',
  content: 'Conteúdo ou modelo',
  messageRef: 'Mensagem',
  operationRef: 'Operação do serviço',
  outputKey: 'Chave dos dados recebidos',
  activityType: 'Atividade',
  connectionId: 'Conexão',
  inputMappings: 'Entrada da atividade',
  scriptFormat: 'Formato do script',
  script: 'Script',
  eventName: 'Evento aguardado',
  deadline: 'Prazo',
  timerMode: 'Tipo de espera',
  duration: 'Duração',
  until: 'Data e horário',
  pairId: 'Abertura correspondente',
  exceptionTrigger: 'Gatilho da borda',
  timeout: 'Tempo limite',
  interrupting: 'Interrompe a atividade',
  eventDefinitions: 'Eventos do bloco',
  eventDefinitionRefs: 'Definições reutilizáveis',
  eventInputs: 'Dados lançados',
  eventOutputs: 'Dados capturados',
  goal: 'Objetivo',
  process: 'Canvas interno',
  called: 'Chamada a outro processo',
  cancelPropagation: 'Se a execução mãe for cancelada',
  outcome: 'Desfecho',
  outcomeLabel: 'Nome do desfecho',
  fields: 'Campos a preencher',
  key: 'Chave nas expressões',
  automatic: 'Decidir sozinho pelas condições',
  dataInputs: 'Dados de entrada',
  dataOutputs: 'Dados de saída',
  milestone: 'Marco do quadro',
  maxPasses: 'Máximo de passagens',
  source: 'Lista de origem',
  maxConcurrency: 'Itens ao mesmo tempo',
  subject: 'Assunto',
  priority: 'Prioridade',
  collection: 'É uma lista',
  itemRef: 'Item de dados',
  repetition: 'Repetir esta etapa',
};

/** Nome que o campo ganha num tipo específico, quando o nome geral não descreve o papel dele ali. */
const KIND_FIELD_LABEL: Readonly<
  Partial<Record<BlockKind, Partial<Record<BlockField, string>>>>
> = {
  approval: { role: 'Papel aprovador' },
  start: { eventDefinitions: 'Gatilho' },
  end: { eventDefinitions: 'Resultados do fim' },
  'throw-event': { eventDefinitions: 'Eventos lançados' },
  exception: { eventDefinitions: 'Eventos capturados' },
  'wait-event': { eventDefinitions: 'Eventos recebidos' },
  timer: { eventDefinitions: 'Tempo da espera' },
  'for-each': { fields: 'Campos do resultado de cada item' },
  'script-task': { fields: 'Resultados do script' },
};

export interface FieldLabelParams {
  readonly kind: BlockKind;
  readonly field: BlockField;
}

/** Nome do campo na tela para o tipo do bloco. */
export function fieldLabel(params: FieldLabelParams): string {
  const { kind, field } = params;
  return KIND_FIELD_LABEL[kind]?.[field] ?? FIELD_LABEL[field];
}

/** Conversões oferecidas no painel de cada tipo. */
export const CONVERSIONS: Readonly<
  Partial<Record<BlockKind, readonly BlockKind[]>>
> = {
  task: ['human-task', 'automated-task'],
};

export interface ConversionReport {
  /** Nomes dos campos preenchidos que o tipo novo não tem. */
  readonly lostFields: readonly string[];
  readonly lostEdgeIds: readonly string[];
  /** Exceções presas ao bloco que saem junto, quando o tipo novo não aceita exceção. */
  readonly lostNodeIds: readonly string[];
}

export interface ConversionParams<N extends GraphNode, E extends GraphEdge> {
  readonly graph: Graph<N, E>;
  readonly nodeId: string;
  readonly to: BlockKind;
}

function hasValue(value: unknown): boolean {
  if (value === undefined || value === null) {
    return false;
  }
  if (typeof value === 'string') {
    return value.trim() !== '';
  }
  if (Array.isArray(value)) {
    return value.length > 0;
  }
  return true;
}

interface ConvertNodeParams<N extends GraphNode> {
  readonly node: N;
  readonly to: BlockKind;
}

function droppedFields(params: ConvertNodeParams<GraphNode>): BlockField[] {
  const { node, to } = params;
  const kept = FIELDS_BY_KIND[to];
  const dropped: BlockField[] = [];
  for (const field of FIELDS_BY_KIND[kindOf(node)]) {
    if (!kept.includes(field) && hasValue(node.data[field])) {
      dropped.push(field);
    }
  }
  return dropped;
}

function convertedNode<N extends GraphNode>(params: ConvertNodeParams<N>): N {
  const { node, to } = params;
  let data: BlockData = node.data;
  for (const field of droppedFields({ node, to })) {
    data = { ...data, [field]: undefined };
  }
  return { ...node, type: to, data };
}

/** O que se perde ao converter o bloco: campos preenchidos, conexões sem ponto no tipo novo e exceções presas. */
export function conversionReport<N extends GraphNode, E extends GraphEdge>(
  params: ConversionParams<N, E>,
): ConversionReport {
  const { graph, nodeId, to } = params;
  const node = graph.nodes.find((candidate) => candidate.id === nodeId);
  if (!node) {
    return { lostFields: [], lostEdgeIds: [], lostNodeIds: [] };
  }
  const kind = kindOf(node);
  const lostFields = droppedFields({ node, to }).map((field) =>
    fieldLabel({ kind, field }),
  );
  const handles = outputHandles({ ...node, type: to });
  const acceptsInput = specOf(to).input !== 'none';
  const lostEdgeIds: string[] = [];
  for (const edge of graph.edges) {
    const lostOutput =
      edge.source === nodeId && !handles.includes(sourceHandleOf(edge));
    const lostInput = edge.target === nodeId && !acceptsInput;
    if (lostOutput || lostInput) {
      lostEdgeIds.push(edge.id);
    }
  }
  const lostNodeIds = acceptsExceptions(to)
    ? []
    : graph.nodes
        .filter((candidate) => candidate.parentId === nodeId)
        .map((candidate) => candidate.id);
  return { lostFields, lostEdgeIds, lostNodeIds };
}

/** Troca o tipo do bloco mantendo id, posição e o que for compatível; o resto sai, como o relatório avisa. */
export function convertBlock<N extends GraphNode, E extends GraphEdge>(
  params: ConversionParams<N, E>,
): Graph<N, E> {
  const { graph, nodeId, to } = params;
  const node = graph.nodes.find((candidate) => candidate.id === nodeId);
  if (!node || kindOf(node) === to) {
    return graph;
  }
  const report = conversionReport(params);
  const nodes: N[] = [];
  for (const candidate of graph.nodes) {
    if (report.lostNodeIds.includes(candidate.id)) {
      continue;
    }
    nodes.push(
      candidate.id === nodeId
        ? convertedNode({ node: candidate, to })
        : candidate,
    );
  }
  const edges = graph.edges.filter((edge) => {
    const touchesLostNode =
      report.lostNodeIds.includes(edge.source) ||
      report.lostNodeIds.includes(edge.target);
    return !report.lostEdgeIds.includes(edge.id) && !touchesLostNode;
  });
  return { nodes, edges };
}
