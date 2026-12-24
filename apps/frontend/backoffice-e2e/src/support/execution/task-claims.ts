import { ServiceRefusal } from '../service-refusal';
import type { AssigneeRecord, TaskRecord } from './records';
import {
  type CandidateRecord,
  giveCandidates,
  hasCandidates,
} from './task-candidates';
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
  if (!isEligible({ world, task, caller })) {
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

export interface AssignCandidatesParams {
  readonly world: ExecutionWorld;
  readonly taskId: string;
  /** A lista inteira, que substitui a que a tarefa tinha. */
  readonly candidates: readonly CandidateRecord[];
}

/** Um item de `fields` na recusa: a pessoa, pelo id, e o motivo. */
interface RefusedPerson {
  readonly name: string;
  readonly message: string;
}

/** Recusa a lista com pessoa de fora do workspace, com um campo por pessoa, pelo id dela. */
function requireMembers({ world, candidates }: AssignCandidatesParams): void {
  const members = new Set(world.board.members.map(({ personId }) => personId));
  const fields: RefusedPerson[] = [];
  for (const candidate of candidates) {
    if (candidate.kind === 'person' && !members.has(candidate.id)) {
      fields.push({
        name: candidate.id,
        message: 'Não participa deste espaço de trabalho.',
      });
    }
  }
  if (fields.length > 0) {
    throw new ServiceRefusal({
      status: UNPROCESSABLE,
      code: 'assignee_not_member',
      message:
        'Quem foi escolhido precisa participar deste espaço de trabalho.',
      details: { fields },
    });
  }
}

/**
 * Troca os candidatos e solta a tarefa, como o `task`: cada pessoa indicada precisa participar do workspace agora; o
 * papel e o agrupamento não são conferidos. A tarefa final recusa com o erro do estado, e os mesmos candidatos numa
 * tarefa livre não mudam nada.
 */
export function assignCandidates(params: AssignCandidatesParams): TaskRecord {
  const { world, taskId, candidates } = params;
  requireMembers(params);
  const task = world.task(taskId);
  requireNotFinal(task);
  if (task.claim === null && hasCandidates({ world, task, candidates })) {
    return task;
  }
  giveCandidates({ world, task, candidates });
  return world.saveTask({ ...task, claim: null });
}

export interface AssignParams {
  readonly world: ExecutionWorld;
  readonly taskId: string;
  readonly assignee: AssigneeRecord;
}

/** Dá a tarefa a um candidato só. */
export function assignTask({
  world,
  taskId,
  assignee,
}: AssignParams): TaskRecord {
  return assignCandidates({ world, taskId, candidates: [assignee] });
}
