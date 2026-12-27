import type { AssigneeRecord, JsonObject } from './records';
import { nodeAt, recordsOf, type StepFormParams, textOf } from './step-graph';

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

/** O nome de cada dado que o bloco manda ao processo chamado, na ordem do desenho. */
export function sentInputsOf(params: StepFormParams): readonly string[] {
  return recordsOf(nodeAt(params).node.data.dataInputs).map(({ key }) =>
    textOf(key),
  );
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

/** A operação de serviço escolhida no bloco; vazia no bloco sem escolha. */
export function operationRefOf(params: StepFormParams): string {
  return textOf(nodeAt(params).node.data.operationRef);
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
