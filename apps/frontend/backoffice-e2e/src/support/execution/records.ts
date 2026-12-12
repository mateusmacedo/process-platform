import type { RunTrigger, TaskState } from '../board-service/execution-port';

/** Valor JSON livre, como o corpo de um fato da linha do tempo. */
export type JsonObject = Readonly<Record<string, unknown>>;

export type RunLifecycle = 'active' | 'paused' | 'cancelling' | 'closed';

export type RunWaiting = 'person' | 'milestone';

/** Uma etapa em curso da execução: a que espera uma pessoa tem a tarefa; a que espera um marco, o nome dele. */
export interface ActivationRecord {
  readonly activationId: string;
  readonly taskId: string | null;
  /** O endereço da etapa no desenho: os ids do caminho separados por `/`, do subprocesso mais externo até ela. */
  readonly step: string;
  readonly stepName: string;
  readonly waiting: RunWaiting;
  readonly milestone: string | null;
}

export type InterventionKind = 'cancel' | 'pause' | 'resume';

export interface PendingRecord {
  readonly kind: InterventionKind;
  readonly requestedBy: string;
  readonly reason: string | null;
  readonly requestedAt: string;
}

export type OutcomeKind =
  | 'completed'
  | 'rejected'
  | 'cancelled'
  | 'expired'
  | 'other';

export interface OutcomeRecord {
  readonly kind: OutcomeKind;
  readonly label: string;
}

export type ClosingCause = 'completed' | 'cancelled' | 'failed';

export interface ClosingRecord {
  readonly cause: ClosingCause;
  readonly outcome: OutcomeRecord | null;
  readonly reason: string | null;
  readonly closedAt: string;
}

/** Um dado do processo: texto, número ou verdadeiro e falso. */
export type DataValue = string | number | boolean;

/**
 * O que uma etapa deixou para as seguintes, como o `run` devolve em `data`: os valores pela chave do dado (a sugerida
 * pelo nome do campo, porque nenhum desenho do e2e escreve a chave), o nome da saída seguida, a observação e as
 * entradas do subprocesso.
 */
export interface StepDataRecord {
  readonly values: Readonly<Record<string, DataValue>>;
  readonly exit: string | null;
  readonly note: string | null;
  readonly inputs: Readonly<Record<string, DataValue>>;
}

/** A execução como o `run` a guarda; `stop` é a parada do roteiro em que ela está. */
export interface RunRecord {
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly processName: string | null;
  readonly bindingKey: string;
  readonly bindingVersion: number;
  readonly milestones: readonly string[];
  readonly trigger: RunTrigger;
  readonly startedBy: string;
  readonly startedAt: string;
  readonly lifecycle: RunLifecycle;
  readonly activations: readonly ActivationRecord[];
  readonly pending: PendingRecord | null;
  readonly closing: ClosingRecord | null;
  /** Os dados do processo, pelo endereço da etapa, na ordem em que as etapas os deixaram. */
  readonly data: Readonly<Record<string, StepDataRecord>>;
  readonly stop: number;
}

/** Um fato da linha do tempo da execução, no formato que o `run` devolve. */
export interface TimelineRecord {
  readonly eventId: string;
  readonly type: string;
  readonly occurredAt: string;
  readonly actor: string;
  readonly correlationId: string;
  readonly causationId: string;
  readonly body: JsonObject;
}

export interface OptionRecord {
  readonly id: string;
  readonly name: string;
}

export interface ExceptionRecord extends OptionRecord {
  /** A exceção que não interrompe deixa a etapa aberta, à espera da decisão dela. */
  readonly interrupting: boolean;
}

export type FieldType =
  | 'text'
  | 'long-text'
  | 'number'
  | 'date'
  | 'choice'
  | 'checkbox';

export interface FieldRecord {
  readonly id: string;
  readonly label: string;
  readonly type: FieldType;
  readonly required: boolean;
  readonly options: readonly string[];
}

export type DecisionAction = 'complete' | 'choose' | 'raise';

export interface DecisionRecord {
  readonly action: DecisionAction;
  readonly exits: readonly string[];
  readonly values: JsonObject;
  readonly note: string | null;
  readonly exception: string | null;
  readonly decidedBy: string;
  readonly decidedAt: string;
}

/** O formulário da etapa, tirado do bloco do desenho da versão: como a pessoa a resolve. */
export interface StepFormRecord {
  readonly stepName: string;
  readonly nodeKind: string;
  readonly resolution: 'complete' | 'choose';
  readonly choices: readonly OptionRecord[];
  readonly exceptions: readonly ExceptionRecord[];
  readonly fields: readonly FieldRecord[];
}

/**
 * Quem responde pela tarefa, como o `task` o devolve: uma pessoa (`person`, pelo id interno), um papel do workspace
 * (`role`, pelo id do papel) ou qualquer membro com a permissão (`anyone`, sem `id`).
 */
export type AssigneeRecord =
  | { readonly kind: 'person' | 'role'; readonly id: string }
  | { readonly kind: 'anyone'; readonly id: null };

/** Quem assumiu a tarefa e quando. */
export interface ClaimRecord {
  readonly personId: string;
  readonly claimedAt: string;
}

/** A tarefa humana como o `task` a guarda. */
export interface TaskRecord extends StepFormRecord {
  readonly taskId: string;
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly step: string;
  readonly state: TaskState;
  /** Os valores com que os campos começam, pelo id do campo: os que o roteiro diz que o interpretador calcularia. */
  readonly initialValues: Readonly<Record<string, string | boolean>>;
  readonly decision: DecisionRecord | null;
  readonly openedAt: string;
  readonly rejection: string | null;
  readonly assignee: AssigneeRecord;
  readonly claim: ClaimRecord | null;
  /** O instante em que a tarefa vence; `null` sem prazo. */
  readonly dueAt: string | null;
}
