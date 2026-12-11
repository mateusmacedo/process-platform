import { ServiceRefusal } from '../service-refusal';
import { bindingVersion, currentBindings } from './bindings';
import { refuseConflict } from './handler';
import type {
  BindingRecord,
  BoardRecord,
  CardRecord,
  ColumnRecord,
} from './records';
import type { BoardWorld } from './world';

const CONFLICT = 409;
const DURING_RUN: readonly string[] = ['decide_task', 'cancel_run'];
const OUTSIDE_RUN: readonly string[] = ['start_run'];
const PENDING_TASK_STATES = new Set(['open', 'blocked']);

export interface BindingFit {
  readonly binding: BindingRecord;
  readonly card: CardRecord;
}

/** Se o vínculo vale para o tipo do card, como o `board` confere na reserva e na guarda das colunas. */
export function servesCard({ binding, card }: BindingFit): boolean {
  const { cardTypeMatch, cardTypeId } = binding.trigger;
  if (cardTypeMatch === 'any') {
    return true;
  }
  if (cardTypeMatch === 'default') {
    return card.typeId === null;
  }
  return card.typeId === cardTypeId;
}

interface GuardRefusal {
  readonly message: string;
  readonly allowedActions: readonly string[];
}

function refuseGuarded({ message, allowedActions }: GuardRefusal): never {
  throw new ServiceRefusal({
    status: CONFLICT,
    code: 'card_guarded_column',
    message,
    details: { allowedActions: [...allowedActions] },
  });
}

interface GuardedMessage {
  readonly card: CardRecord;
  readonly column: ColumnRecord;
  readonly binding: BindingRecord;
}

function guardedMessage({ card, column, binding }: GuardedMessage): string {
  return `A coluna ${column.name} é protegida: o cartão ${card.title} só entra nela levado pelo processo do vínculo ${binding.bindingKey}.`;
}

export interface ColumnEntry {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  /** O card como estava antes do movimento. */
  readonly card: CardRecord;
  readonly column: ColumnRecord;
}

interface RunEntry extends ColumnEntry {
  /** O vínculo fixado na reserva da execução do card. */
  readonly binding: BindingRecord;
}

function requireDuringRun({ card, column, binding }: RunEntry): void {
  if (binding.manualColumnChangesDuringRun === 'blocked') {
    refuseGuarded({
      message: `O cartão ${card.title} está em execução, e o vínculo ${binding.bindingKey} não deixa mudá-lo de coluna à mão: decida a etapa do processo ou cancele a execução.`,
      allowedActions: DURING_RUN,
    });
  }
  if (binding.guardedColumnIds.includes(column.id)) {
    refuseGuarded({
      message: guardedMessage({ card, column, binding }),
      allowedActions: DURING_RUN,
    });
  }
}

/** Recusa a entrada numa coluna que o vínculo em uso protege, para o card sem execução (criação e movimento). */
export function requireOutsideRun(entry: ColumnEntry): void {
  const { board, card, column } = entry;
  for (const binding of currentBindings(board)) {
    const guards = binding.guardedColumnIds.includes(column.id);
    if (guards && servesCard({ binding, card })) {
      refuseGuarded({
        message: guardedMessage({ card, column, binding }),
        allowedActions: OUTSIDE_RUN,
      });
    }
  }
}

/**
 * A guarda das colunas no movimento de uma pessoa, como o `ColumnGuard` do `board`: durante a execução vale o vínculo
 * fixado na reserva; fora dela, os vínculos em uso. O card filho que executa uma etapa passa livre.
 */
export function requireColumnEntry(entry: ColumnEntry): void {
  const { board, card, column } = entry;
  if (column.id === card.columnId || card.delegatedTaskId !== null) {
    return;
  }
  if (card.run === null) {
    requireOutsideRun(entry);
    return;
  }
  const pinned = bindingVersion({
    board,
    bindingKey: card.run.bindingKey,
    version: card.run.bindingVersion,
  });
  if (pinned !== undefined) {
    requireDuringRun({ ...entry, binding: pinned });
  }
}

/**
 * As barreiras da conclusão que dependem do processo: o card filho só entra com a etapa dele resolvida (a que pede
 * dados se resolve pela decisão; a pausada espera a retomada), e, com `doneWaitsProcess`, o card com execução espera
 * o fim dela.
 */
export function requireProcessAtDone(entry: ColumnEntry): void {
  const { board, card, column } = entry;
  if (column.id !== board.doneColumnId) {
    return;
  }
  if (card.delegatedTaskId !== null) {
    requireStepResolved({ ...entry, taskId: card.delegatedTaskId });
  }
  if (board.rules.includes('doneWaitsProcess') && card.run !== null) {
    refuseConflict({
      code: 'card_blocked',
      message: `O cartão ${card.title} tem um processo em andamento: conclua ou cancele o processo antes de levar o cartão para ${column.name}.`,
    });
  }
}

interface StepEntry extends ColumnEntry {
  /** A tarefa da etapa que o card filho executa. */
  readonly taskId: string;
}

function requireStepResolved({ world, card, column, taskId }: StepEntry): void {
  const task = world.execution.task(taskId);
  if (task === undefined || !PENDING_TASK_STATES.has(task.state)) {
    return;
  }
  if (task.needsInput) {
    refuseConflict({
      code: 'card_blocked',
      message: `O cartão ${card.title} executa a etapa ${task.stepName}, que ainda pede dados: resolva a etapa antes de levar o cartão para ${column.name}.`,
    });
  }
  if (task.state === 'blocked') {
    refuseConflict({
      code: 'run_paused',
      message: `A execução da etapa ${task.stepName} está pausada: retome-a antes de levar o cartão ${card.title} para ${column.name}.`,
    });
  }
}
