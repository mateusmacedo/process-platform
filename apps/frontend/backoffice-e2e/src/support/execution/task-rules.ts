import { ServiceRefusal } from '../service-refusal';
import type { TaskRecord } from './records';
import {
  type CandidateRecord,
  candidatesOf,
  type TaskInWorld,
} from './task-candidates';
import type { ExecutionWorld } from './world';

const FORBIDDEN = 403;
const CONFLICT = 409;

export const READ_RUNS = 'executions:read';
export const READ_TASKS = 'tasks:read';
export const COMPLETE_TASKS = 'tasks:complete';
export const ASSIGN_TASKS = 'tasks:assign';

/**
 * Quem pede ao `task`: a pessoa da sessão de teste, as permissões dela no workspace ativo e os papéis que ela tem lá
 * agora, como o `task` lê do `access` a cada pedido.
 */
export interface TaskCaller {
  readonly personId: string;
  readonly permissions: ReadonlySet<string>;
  readonly roles: ReadonlySet<string>;
}

/** A recusa `403 forbidden` de quem não tem a permissão no workspace. */
export function requirePermission(
  caller: TaskCaller,
  permission: string,
): void {
  if (!caller.permissions.has(permission)) {
    throw new ServiceRefusal({
      status: FORBIDDEN,
      code: 'forbidden',
      message: `Você não tem a permissão ${permission} neste espaço de trabalho`,
    });
  }
}

/** A tarefa que alguém pede ao `task`, no workspace em que estão os candidatos dela e o diretório. */
export interface TaskAccess extends TaskInWorld {
  readonly caller: TaskCaller;
}

interface Admission {
  readonly world: ExecutionWorld;
  readonly candidate: CandidateRecord;
  readonly caller: TaskCaller;
}

/** Quem pede é a pessoa indicada, tem o papel ou está no agrupamento agora, ou o candidato é qualquer membro. */
function admits({ world, candidate, caller }: Admission): boolean {
  if (candidate.kind === 'anyone') {
    return true;
  }
  if (candidate.kind === 'person') {
    return candidate.id === caller.personId;
  }
  if (candidate.kind === 'role') {
    return caller.roles.has(candidate.id);
  }
  return world.board
    .groupsOf(caller.personId)
    .some(({ kind, id }) => kind === candidate.kind && id === candidate.id);
}

/** Responde pela tarefa quem é um dos candidatos dela agora. */
export function isEligible({ world, task, caller }: TaskAccess): boolean {
  return candidatesOf({ world, task }).some((candidate) =>
    admits({ world, candidate, caller }),
  );
}

/** Vê a tarefa quem responde por ela ou quem distribui as tarefas (`tasks:assign`). */
export function isVisible(access: TaskAccess): boolean {
  return access.caller.permissions.has(ASSIGN_TASKS) || isEligible(access);
}

/** O prazo já venceu: o `dueAt` chegou. */
export function isDue(task: TaskRecord, now: Date = new Date()): boolean {
  return task.dueAt !== null && Date.parse(task.dueAt) <= now.getTime();
}

function refuseByState(task: TaskRecord): never {
  if (task.state === 'expired') {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'task_expired',
      message: 'O prazo desta tarefa venceu.',
    });
  }
  if (task.state === 'superseded') {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'task_superseded',
      message: 'A etapa desta tarefa já foi resolvida sem ela.',
    });
  }
  throw new ServiceRefusal({
    status: CONFLICT,
    code: 'task_closed',
    message: `A etapa ${task.stepName} já foi decidida ou fechada.`,
  });
}

/** A tarefa em estado final recusa com o erro do estado: vencida, superada ou fechada. */
export function requireNotFinal(task: TaskRecord): void {
  const final =
    task.state === 'expired' ||
    task.state === 'superseded' ||
    task.state === 'closed';
  if (final) {
    refuseByState(task);
  }
}

/** Só a tarefa aberta, ou bloqueada pela pausa, aceita a ação da pessoa. */
export function requireActionable(task: TaskRecord): void {
  if (task.state !== 'open' && task.state !== 'blocked') {
    refuseByState(task);
  }
}

/** A tarefa com o prazo vencido recusa com `task_expired`, mesmo antes de o `run` a fechar. */
export function requireNotDue(task: TaskRecord): void {
  if (isDue(task)) {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'task_expired',
      message: 'O prazo desta tarefa venceu.',
    });
  }
}

function refuseNotAssignee(message: string): never {
  throw new ServiceRefusal({
    status: FORBIDDEN,
    code: 'not_assignee',
    message,
  });
}

/** Quem pede pela API responde pela tarefa, conferido depois do estado e do prazo, como no serviço. */
export function requireResponsible(access: TaskAccess): void {
  requireActionable(access.task);
  requireNotDue(access.task);
  if (!isEligible(access)) {
    refuseNotAssignee('Você não responde por esta tarefa.');
  }
}

/**
 * A tarefa recebe agora a decisão ou o arquivo dela, na ordem do serviço: o estado final ou decidido, o prazo vencido,
 * com quem ela está (sem `by`, o `board` já conferiu) e a pausa.
 *
 * NOTE: se quem pede responde pela tarefa é conferido antes, no `requireResponsible`, que recebe o workspace com os
 * candidatos e o diretório.
 */
export function requireAccepting(task: TaskRecord, by?: TaskCaller): void {
  requireActionable(task);
  requireNotDue(task);
  const heldByOther =
    task.claim !== null && task.claim.personId !== by?.personId;
  if (by !== undefined && heldByOther) {
    refuseNotAssignee('Outra pessoa já assumiu esta tarefa.');
  }
  if (task.state === 'blocked') {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'run_paused',
      message: `A execução da etapa ${task.stepName} está pausada: retome-a para decidir.`,
    });
  }
}
