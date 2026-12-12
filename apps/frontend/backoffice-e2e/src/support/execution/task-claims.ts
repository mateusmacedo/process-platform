import { ServiceRefusal } from '../service-refusal';
import type { AssigneeRecord, TaskRecord } from './records';
import {
  isEligible,
  requireActionable,
  requireNotDue,
  requireNotFinal,
  type TaskCaller,
} from './task-rules';
import type { ExecutionWorld } from './world';

const FORBIDDEN = 403;
const CONFLICT = 409;
const UNPROCESSABLE = 422;

export interface ClaimParams {
  readonly world: ExecutionWorld;
  readonly taskId: string;
  readonly caller: TaskCaller;
}

/**
 * A pessoa assume a tarefa aberta, ou bloqueada pela pausa, por que responde, como o `task`: o estado, o prazo, quem
 * responde e quem já assumiu, nessa ordem; assumir de novo a que já é dela não muda nada.
 */
export function claimTask({ world, taskId, caller }: ClaimParams): TaskRecord {
  const task = world.task(taskId);
  requireActionable(task);
  requireNotDue(task);
  if (!isEligible(task, caller)) {
    throw new ServiceRefusal({
      status: FORBIDDEN,
      code: 'not_eligible',
      message: 'Você não responde por esta tarefa.',
    });
  }
  if (task.claim !== null) {
    if (task.claim.personId === caller.personId) {
      return task;
    }
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'task_already_claimed',
      message: 'Outra pessoa já assumiu esta tarefa.',
    });
  }
  return world.saveTask({
    ...task,
    claim: {
      personId: caller.personId,
      claimedAt: new Date().toISOString(),
    },
  });
}

/** Quem assumiu devolve a tarefa; a que ninguém assumiu fica como está, e a de outra pessoa recusa. */
export function releaseTask({
  world,
  taskId,
  caller,
}: ClaimParams): TaskRecord {
  const task = world.task(taskId);
  if (task.claim === null) {
    return task;
  }
  if (task.claim.personId !== caller.personId) {
    throw new ServiceRefusal({
      status: FORBIDDEN,
      code: 'not_assignee',
      message: 'Só quem assumiu a tarefa pode devolvê-la.',
    });
  }
  requireActionable(task);
  return world.saveTask({ ...task, claim: null });
}

export interface AssignParams {
  readonly world: ExecutionWorld;
  readonly taskId: string;
  readonly assignee: AssigneeRecord;
}

function sameAssignee(left: AssigneeRecord, right: AssigneeRecord): boolean {
  return left.kind === right.kind && left.id === right.id;
}

/**
 * Troca o responsável e solta a tarefa, como o `task`: a pessoa escolhida precisa participar do workspace agora; o
 * papel não é conferido. A tarefa final recusa com o erro do estado.
 */
export function assignTask({
  world,
  taskId,
  assignee,
}: AssignParams): TaskRecord {
  if (
    assignee.kind === 'person' &&
    !world.board.members.some((member) => member.personId === assignee.id)
  ) {
    throw new ServiceRefusal({
      status: UNPROCESSABLE,
      code: 'assignee_not_member',
      message: 'A pessoa escolhida não participa deste espaço de trabalho.',
    });
  }
  const task = world.task(taskId);
  requireNotFinal(task);
  if (sameAssignee(task.assignee, assignee) && task.claim === null) {
    return task;
  }
  return world.saveTask({ ...task, assignee, claim: null });
}
