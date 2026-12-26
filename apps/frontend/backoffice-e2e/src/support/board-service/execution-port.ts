import type { BindingRecord, CardRecord, EventStartKind } from './records';

/** Como a execução começou: o card entrou na coluna de início do vínculo, uma pessoa a iniciou no card, uma regra a iniciou ou um evento a começou. */
export type RunTrigger = 'column' | 'manual' | 'automation' | 'event';

/** Um Início do canvas principal de uma versão publicada; `none` é o que uma pessoa ou a coluna começa. */
export interface ProcessStartRecord {
  readonly nodeId: string;
  readonly name: string;
  readonly kind: EventStartKind | 'none';
  readonly eventName?: string;
}

export interface ProcessVersionRef {
  readonly processId: string;
  readonly version: number;
}

/** A execução que o `board` reservou para o card, no vínculo em uso, e que o `run` começa. */
export interface RunReservation {
  readonly runId: string;
  readonly card: CardRecord;
  readonly binding: BindingRecord;
  readonly trigger: RunTrigger;
  /** O Início por onde a execução começa; sem ele, o único sem gatilho do desenho. */
  readonly start?: ProcessStartRecord;
  /** Quem moveu ou iniciou: a pessoa logada no e2e, ou `system` quando foi um evento. */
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
 * de conclusão pedida) e responder o marco que esperava vaga (`card.milestone-applied.v1`). E o que ele lê do `process`:
 * os Inícios da versão que um vínculo cita.
 */
export interface ExecutionPort {
  readonly startRun: (reservation: RunReservation) => void;
  /** A tarefa do workspace; `undefined` quando ela não existe. */
  readonly task: (taskId: string) => ProcessTask | undefined;
  readonly completeByChild: (taskId: string) => void;
  readonly settleMilestone: (settlement: MilestoneSettlement) => void;
  /** Os Inícios da versão publicada; vazio quando ela não existe. */
  readonly startsOf: (
    version: ProcessVersionRef,
  ) => readonly ProcessStartRecord[];
}
