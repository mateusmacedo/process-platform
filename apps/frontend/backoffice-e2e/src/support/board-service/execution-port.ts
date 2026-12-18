import type { BindingRecord, CardRecord } from './records';

/** Como a execução começou: o card entrou na coluna de início do vínculo, ou uma pessoa a iniciou no card. */
export type RunTrigger = 'column' | 'manual' | 'automation';

/** A execução que o `board` reservou para o card, no vínculo em uso, e que o `run` começa. */
export interface RunReservation {
  readonly runId: string;
  readonly card: CardRecord;
  readonly binding: BindingRecord;
  readonly trigger: RunTrigger;
  /** Quem moveu ou iniciou: a pessoa logada no e2e. */
  readonly actor: string;
}

export type TaskState =
  | 'open'
  | 'blocked'
  | 'decided'
  | 'superseded'
  | 'closed'
  | 'expired';

/** A tarefa como o `board` a lê do `task`, para delegar a etapa e levar o card filho à conclusão. */
export interface ProcessTask {
  readonly taskId: string;
  readonly runId: string;
  readonly cardId: string;
  readonly stepName: string;
  readonly state: TaskState;
  /** A etapa pede uma escolha ou um campo obrigatório, e só se resolve pela decisão. */
  readonly needsInput: boolean;
}

/** O marco que esperava vaga, aplicado quando o card entrou na coluna. */
export interface MilestoneSettlement {
  readonly runId: string;
  readonly milestone: string;
}

/**
 * O que o `board` simulado pede ao `run` e ao `task` simulados: começar a execução reservada (a mensagem de início),
 * ler a tarefa (a consulta do `board` ao `task`), concluir a etapa do card filho que chegou à conclusão (a mensagem
 * de conclusão pedida) e responder o marco que esperava vaga (`card.milestone-applied.v1`).
 */
export interface ExecutionPort {
  readonly startRun: (reservation: RunReservation) => void;
  /** A tarefa do workspace; `undefined` quando ela não existe. */
  readonly task: (taskId: string) => ProcessTask | undefined;
  readonly completeByChild: (taskId: string) => void;
  readonly settleMilestone: (settlement: MilestoneSettlement) => void;
}
