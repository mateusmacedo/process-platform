/** Valor JSON livre, como os valores dos campos do tipo. */
export type JsonObject = Readonly<Record<string, unknown>>;

export interface WipRecord {
  readonly limit: number;
  readonly strict: boolean;
}

export interface ColumnRecord {
  readonly id: string;
  readonly name: string;
  readonly wip: WipRecord | null;
  readonly hidden: boolean;
  readonly locked: boolean;
  readonly revision: number;
}

export interface CardTypeRecord {
  readonly id: string;
  readonly name: string;
  readonly color: string;
  readonly fields: JsonObject;
  readonly revision: number;
}

export interface LabelRecord {
  readonly id: string;
  readonly name: string;
  readonly color: string;
}

/** O tipo de card que o vínculo aceita: qualquer um, o card sem tipo ou um tipo do catálogo. */
export type CardTypeMatch = 'any' | 'default' | 'catalog';

/** O que começa o processo do vínculo: o card que uma pessoa põe na coluna, ou um evento que o desenho espera. */
export type BindingTriggerKind = 'column' | 'event';

export type EventStartKind = 'timer' | 'signal' | 'message';

/** Um Início por evento da versão vinculada, como o `board` o guarda na ativação. */
export interface EventStartRecord {
  readonly nodeId: string;
  readonly name: string;
  readonly kind: EventStartKind;
  /** O nome do sinal ou da mensagem; o tempo não tem. */
  readonly eventName?: string;
}

export interface BindingTriggerRecord {
  readonly kind: BindingTriggerKind;
  /** A coluna de início: o card que uma pessoa põe nela começa o processo. No vínculo por evento, a em que o card nasce. */
  readonly columnId: string;
  readonly cardTypeMatch: CardTypeMatch;
  readonly cardTypeId: string | null;
  /** O Início sem gatilho que a pessoa escolheu, só no vínculo por coluna. */
  readonly startNodeId?: string;
  /** Os Inícios que o vínculo espera, só no por evento. */
  readonly starts?: readonly EventStartRecord[];
}

/** As ocorrências do vínculo por evento que não viraram card, por motivo. */
export interface RefusedOccurrenceRecord {
  readonly code: string;
  readonly count: number;
  readonly lastAt: string;
}

export interface OccurrencesRecord {
  /** As que esperam o quadro criar o card. */
  readonly waiting: number;
  readonly refused: readonly RefusedOccurrenceRecord[];
}

/** Para onde o card vai quando o processo chega ao marco. */
export interface MilestoneRecord {
  readonly milestone: string;
  readonly columnId: string;
}

export type ManualColumnChanges = 'allowed' | 'blocked';

/** O que o marco faz com a coluna de destino cheia pelo limite rígido: esperar a vaga ou passar do limite. */
export type AutomatedMoveAtCapacity = 'wait' | 'exceed';

/** Uma versão de um vínculo do quadro; a remoção grava a versão seguinte, inativa. */
export interface BindingRecord {
  readonly bindingKey: string;
  readonly version: number;
  readonly trigger: BindingTriggerRecord;
  readonly processId: string;
  readonly processVersion: number;
  readonly milestones: readonly MilestoneRecord[];
  readonly guardedColumnIds: readonly string[];
  readonly manualColumnChangesDuringRun: ManualColumnChanges;
  readonly onAutomatedMoveAtCapacity: AutomatedMoveAtCapacity;
  readonly activatedBy: string;
  readonly activatedAt: string;
  readonly active: boolean;
  /** O que o quadro contou dos eventos; sem ele, todos viraram card. */
  readonly occurrences?: OccurrencesRecord;
}

export interface BoardRecord {
  readonly id: string;
  readonly workspaceId: string;
  readonly name: string;
  readonly codePrefix: string;
  readonly rules: readonly string[];
  readonly doneColumnId: string | null;
  readonly labels: readonly LabelRecord[];
  /** Todas as versões de cada vínculo, na ordem em que foram gravadas: a última de cada chave é a cabeça. */
  readonly bindings: readonly BindingRecord[];
  readonly revision: number;
  readonly columns: readonly ColumnRecord[];
  readonly cardTypes: readonly CardTypeRecord[];
  readonly nextNumber: number;
}

export interface ChecklistItemRecord {
  readonly id: string;
  readonly text: string;
  readonly done: boolean;
}

export interface ArchivedRecord {
  readonly at: string;
  readonly rootId: string;
}

/** A execução reservada para o card: a do vínculo fixado na reserva, que guarda as colunas durante o processo. */
export interface CardRunRecord {
  readonly runId: string;
  readonly bindingKey: string;
  readonly bindingVersion: number;
}

export type CapacityWaitState = 'waiting' | 'expired';

/** A espera do card por vaga na coluna do marco, como o `board` guarda no card e na fila da coluna. */
export interface CapacityWaitRecord {
  readonly columnId: string;
  readonly milestone: string;
  readonly runId: string;
  readonly since: string;
  readonly deadline: string;
  readonly state: CapacityWaitState;
  /** A ordem de chegada na fila da coluna: a menor entra primeiro. */
  readonly arrival: number;
}

export interface CardRecord {
  readonly id: string;
  readonly boardId: string;
  readonly columnId: string;
  readonly number: number;
  readonly title: string;
  readonly description: string;
  readonly typeId: string | null;
  readonly fields: JsonObject;
  readonly labelIds: readonly string[];
  readonly dueDate: string | null;
  readonly dueDone: boolean;
  readonly checklist: readonly ChecklistItemRecord[];
  readonly assigneeId: string | null;
  readonly parentId: string | null;
  readonly blockedBy: readonly string[];
  readonly relatedCardIds: readonly string[];
  readonly archived: ArchivedRecord | null;
  readonly run: CardRunRecord | null;
  /** A tarefa da etapa que este card filho executa para o card dono. */
  readonly delegatedTaskId: string | null;
  /** A espera por vaga na coluna do marco que a execução pediu. */
  readonly capacityWait: CapacityWaitRecord | null;
  readonly revision: number;
  /** A ordem do card na coluna; menor vem antes. */
  readonly position: number;
}

export interface CommentRecord {
  readonly id: string;
  readonly cardId: string;
  readonly authorId: string;
  readonly text: string;
  readonly createdAt: string;
}

export interface AttachmentRecord {
  readonly id: string;
  readonly cardId: string;
  readonly name: string;
  readonly kind: 'file' | 'link';
  readonly mediaType: string | null;
  readonly size: number | null;
  readonly url: string | null;
  readonly addedBy: string;
  readonly addedAt: string;
  /** O conteúdo do arquivo, para o download; `null` no link. */
  readonly content: Buffer | null;
}

export interface ActivityRecord {
  readonly eventId: string;
  readonly type: string;
  readonly occurredAt: string;
  readonly actor: string;
  readonly correlationId: string;
  readonly causationId: string | null;
  readonly body: JsonObject;
  /** A automação que fez o efeito; ausente quando foi uma pessoa. */
  readonly automation?: { readonly id: string; readonly name: string };
}

/** Uma automação do quadro como o `board` a guarda: a definição que a pessoa mandou e a revisão da gravação. */
export interface AutomationRecord {
  readonly id: string;
  readonly boardId: string;
  readonly name: string;
  readonly enabled: boolean;
  readonly trigger: JsonObject;
  readonly condition?: string;
  readonly actions: readonly JsonObject[];
  readonly revision: number;
  readonly createdAt: string;
  readonly createdBy: string;
  readonly updatedAt: string;
  readonly updatedBy: string;
}

/** O resultado de uma ação numa execução do histórico, como o `board` o devolve. */
export interface AutomationActionResultRecord {
  readonly position: number;
  readonly kind: string;
  readonly outcome: string;
  readonly reason: string | null;
}

/** Uma execução do histórico de uma automação: o evento, a situação e o resultado de cada ação. */
export interface AutomationExecutionRecord {
  readonly eventId: string;
  readonly eventType: string;
  readonly depth: number;
  readonly at: string;
  readonly status: string;
  readonly reason: string | null;
  readonly detail: string | null;
  readonly actions: readonly AutomationActionResultRecord[];
}

/** Um campo que o `board` recusa numa automação, com o motivo, como no `422 automation_invalid`. */
export interface AutomationFieldRefusal {
  readonly name: string;
  readonly message: string;
}
