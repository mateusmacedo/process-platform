import type {
  AssigneeRecord,
  ExceptionRecord,
  FieldRecord,
  FieldType,
  JsonObject,
  ListItemType,
  OptionRecord,
  StepFormRecord,
} from './records';

const STEP_REF_SEPARATOR = '/';
/** Os tipos de bloco que viram tarefa, como o `nodeKind` do OpenAPI do `task`. */
const TASK_NODE_KINDS = new Set([
  'task',
  'human-task',
  'approval',
  'decision',
  'inclusive-split',
  'subprocess',
  'automated-task',
  'send-message',
  'timer',
  'wait-event',
  'for-each',
]);
/** O teto do "para cada" que o processo aceita; fora dele, o rascunho simulado abre um item por vez. */
const MIN_CONCURRENCY = 1;
const MAX_CONCURRENCY = 10;
const CHOSEN_KINDS = new Set(['approval', 'decision', 'inclusive-split']);
const APPROVAL_CHOICES: readonly OptionRecord[] = [
  { id: 'approved', name: 'Aprovado' },
  { id: 'rejected', name: 'Rejeitado' },
];
const FIELD_TYPES: readonly FieldType[] = [
  'text',
  'long-text',
  'number',
  'date',
  'choice',
  'checkbox',
  'list',
];
const ITEM_TYPES: readonly ListItemType[] = ['text', 'number', 'date'];

interface GraphNode {
  readonly id: string;
  readonly type: string;
  readonly parentId?: string;
  readonly data: JsonObject;
}

interface Graph {
  readonly nodes: readonly GraphNode[];
}

function graphOf(value: unknown): Graph {
  const graph = (value ?? {}) as JsonObject;
  const nodes = Array.isArray(graph.nodes) ? graph.nodes : [];
  return { nodes: nodes as readonly GraphNode[] };
}

export interface StepFormParams {
  /** O desenho da versão publicada em que a execução corre. */
  readonly document: JsonObject;
  readonly step: string;
}

interface NodeAt {
  readonly graph: Graph;
  readonly node: GraphNode;
}

/** O bloco do endereço da etapa, descendo pelos canvases internos dos subprocessos (`data.process`). */
function nodeAt({ document, step }: StepFormParams): NodeAt {
  let graph = graphOf(document.graph);
  let found: GraphNode | undefined;
  for (const id of step.split(STEP_REF_SEPARATOR)) {
    if (found !== undefined) {
      graph = graphOf(found.data.process);
    }
    found = graph.nodes.find((node) => node.id === id);
    if (found === undefined) {
      throw new Error(
        `O roteiro do e2e cita a etapa ${step}, que não existe no desenho.`,
      );
    }
  }
  if (found === undefined) {
    throw new Error('O roteiro do e2e cita uma etapa sem endereço.');
  }
  return { graph, node: found };
}

function textOf(value: unknown): string {
  return typeof value === 'string' ? value : '';
}

function choicesOf(node: GraphNode): OptionRecord[] {
  if (node.type === 'approval') {
    return [...APPROVAL_CHOICES];
  }
  const branches = Array.isArray(node.data.branches) ? node.data.branches : [];
  const choices: OptionRecord[] = [];
  for (const branch of branches as readonly JsonObject[]) {
    choices.push({ id: textOf(branch.id), name: textOf(branch.label) });
  }
  return choices;
}

function exceptionsOf({ graph, node }: NodeAt): ExceptionRecord[] {
  const exceptions: ExceptionRecord[] = [];
  for (const candidate of graph.nodes) {
    const attached =
      candidate.type === 'exception' && candidate.parentId === node.id;
    if (attached) {
      exceptions.push({
        id: candidate.id,
        name: textOf(candidate.data.label),
        interrupting: candidate.data.interrupting !== false,
      });
    }
  }
  return exceptions;
}

function fieldTypeOf(value: unknown): FieldType {
  return FIELD_TYPES.find((type) => type === value) ?? 'text';
}

/** O tipo dos itens da lista de valores, só nela; o `task` não devolve a chave nos outros tipos. */
function itemTypeOf(field: JsonObject): Pick<FieldRecord, 'itemType'> {
  const itemType = ITEM_TYPES.find((type) => type === field.itemType);
  return field.type === 'list' && itemType !== undefined ? { itemType } : {};
}

function fieldsOf(node: GraphNode): FieldRecord[] {
  const raw = Array.isArray(node.data.fields) ? node.data.fields : [];
  const fields: FieldRecord[] = [];
  for (const field of raw as readonly JsonObject[]) {
    const options = Array.isArray(field.options) ? field.options : [];
    fields.push({
      id: textOf(field.id),
      label: textOf(field.label),
      type: fieldTypeOf(field.type),
      required: field.required === true,
      options: options.map(String),
      ...itemTypeOf(field),
    });
  }
  return fields;
}

/** Quantos itens o "para cada" deixa abertos ao mesmo tempo, pelo bloco do desenho; fora de 1 a 10, um por vez. */
export function maxConcurrencyOf(params: StepFormParams): number {
  const value = nodeAt(params).node.data.maxConcurrency;
  const valid =
    typeof value === 'number' &&
    Number.isInteger(value) &&
    value >= MIN_CONCURRENCY &&
    value <= MAX_CONCURRENCY;
  return valid ? value : MIN_CONCURRENCY;
}

/** O nome da etapa no bloco do desenho, de qualquer tipo, como o `run` o devolve na etapa em curso. */
export function stepNameOf(params: StepFormParams): string {
  return textOf(nodeAt(params).node.data.label);
}

/** O evento que a espera por evento aguarda, pelo bloco do desenho; `undefined` quando o bloco não o define. */
export function eventNameOf(params: StepFormParams): string | undefined {
  const value = textOf(nodeAt(params).node.data.eventName).trim();
  return value === '' ? undefined : value;
}

const EXPIRY_KINDS = ['expired-path', 'open-incident', 'reassign'] as const;
const CANCEL_PROPAGATIONS = ['cancel', 'let-finish'] as const;
const UNIT_MS: Readonly<Record<string, number>> = {
  minutes: 60_000,
  hours: 3_600_000,
  days: 86_400_000,
  weeks: 604_800_000,
};

export type ExpiryKind = (typeof EXPIRY_KINDS)[number];

/** O que o bloco da tarefa faz quando o prazo vence, e o prazo dele em milissegundos. */
export interface ExpiryOfStep {
  readonly kind: ExpiryKind;
  /** O responsável da política `reassign`; `null` sem um válido (pessoa ou papel), e a tarefa mantém o dela. */
  readonly assignee: AssigneeRecord | null;
  /** O prazo de atendimento (`dueIn`); `null` sem ele. */
  readonly dueInMs: number | null;
}

function expiryAssigneeOf(value: unknown): AssigneeRecord | null {
  const raw = (value ?? {}) as JsonObject;
  const id = textOf(raw.id);
  if ((raw.kind === 'person' || raw.kind === 'role') && id !== '') {
    return { kind: raw.kind, id };
  }
  return null;
}

function dueInMsOf(value: unknown): number | null {
  const raw = (value ?? {}) as JsonObject;
  const unit = UNIT_MS[textOf(raw.unit)];
  if (typeof raw.amount !== 'number' || unit === undefined) {
    return null;
  }
  return raw.amount * unit;
}

/**
 * A política de vencimento da tarefa pelo bloco do desenho (`onExpiry`, ausente vale o caminho de vencimento) com o
 * responsável da reatribuição (`expiryAssignee`) e o prazo (`dueIn`).
 */
export function expiryOf(params: StepFormParams): ExpiryOfStep {
  const { data } = nodeAt(params).node;
  const kind = EXPIRY_KINDS.find((candidate) => candidate === data.onExpiry);
  return {
    kind: kind ?? 'expired-path',
    assignee: expiryAssigneeOf(data.expiryAssignee),
    dueInMs: dueInMsOf(data.dueIn),
  };
}

/** A versão publicada que o subprocesso chama (`called`); `null` quando o bloco não chama nenhuma. */
export interface CalledOfStep {
  readonly processId: string;
  readonly version: number;
}

export function calledOf(params: StepFormParams): CalledOfStep | null {
  const raw = (nodeAt(params).node.data.called ?? {}) as JsonObject;
  const processId = textOf(raw.definitionId);
  if (processId === '' || typeof raw.version !== 'number') {
    return null;
  }
  return { processId, version: raw.version };
}

/** A atividade que o bloco manda ao worker: o tipo como `<nome>.v<versão>` e a conexão do workspace. */
export interface ActivityOfStep {
  readonly activityType: string;
  readonly connectionId: string;
}

/** A atividade do bloco (`activityType` e `connectionId`); `null` quando o bloco não diz as duas. */
export function activityOf(params: StepFormParams): ActivityOfStep | null {
  const { data } = nodeAt(params).node;
  const activityType = textOf(data.activityType).trim();
  const connectionId = textOf(data.connectionId).trim();
  if (activityType === '' || connectionId === '') {
    return null;
  }
  return { activityType, connectionId };
}

export type CancelPropagation = (typeof CANCEL_PROPAGATIONS)[number];

/** O que acontece com a filha quando a mãe é cancelada, pelo bloco (`cancelPropagation`); ausente vale `cancel`. */
export function cancelPropagationOf(params: StepFormParams): CancelPropagation {
  const { data } = nodeAt(params).node;
  return (
    CANCEL_PROPAGATIONS.find(
      (candidate) => candidate === data.cancelPropagation,
    ) ?? 'cancel'
  );
}

/** As chaves das saídas do subprocesso (`dataOutputs`), na ordem do desenho. */
export function outputKeysOf(params: StepFormParams): readonly string[] {
  const { data } = nodeAt(params).node;
  const outputs = Array.isArray(data.dataOutputs) ? data.dataOutputs : [];
  return (outputs as readonly JsonObject[])
    .map((output) => textOf(output.key))
    .filter((key) => key !== '');
}

/** Os tipos de bloco que têm `compensation` no catálogo: os que fazem algo que pode ser desfeito. */
const COMPENSABLE_KINDS = new Set([
  'human-task',
  'approval',
  'automated-task',
  'send-message',
]);

/** O que desfazer a etapa concluída, pelo bloco: o texto e quem desfaz (`null` vale o responsável do cartão). */
export interface CompensationOfStep {
  readonly description: string;
  readonly assignee: AssigneeRecord | null;
}

/**
 * A compensação do bloco (`compensation`, aparada; em branco é ausente) e o responsável dela (`compensationAssignee`,
 * pessoa ou papel); `null` quando o tipo do bloco não compensa ou o texto falta.
 */
export function compensationFor(
  params: StepFormParams,
): CompensationOfStep | null {
  const { node } = nodeAt(params);
  const description = textOf(node.data.compensation).trim();
  if (!COMPENSABLE_KINDS.has(node.type) || description === '') {
    return null;
  }
  return {
    description,
    assignee: expiryAssigneeOf(node.data.compensationAssignee),
  };
}

/**
 * O formulário da tarefa tirado do bloco do desenho, como o `run` o manda ao `task`: o nome, o tipo, se a pessoa
 * conclui ou escolhe o caminho (aprovação, decisão e decisão inclusiva), os caminhos, as exceções presas ao bloco e os
 * campos a preencher.
 */
export function stepFormOf({ document, step }: StepFormParams): StepFormRecord {
  const at = nodeAt({ document, step });
  const { node } = at;
  if (!TASK_NODE_KINDS.has(node.type)) {
    throw new Error(`A etapa ${step} (${node.type}) não espera uma pessoa.`);
  }
  const chosen = CHOSEN_KINDS.has(node.type);
  return {
    stepName: textOf(node.data.label),
    nodeKind: node.type,
    resolution: chosen ? 'choose' : 'complete',
    choices: chosen ? choicesOf(node) : [],
    exceptions: exceptionsOf(at),
    fields: fieldsOf(node),
  };
}
