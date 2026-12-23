import { ServiceRefusal } from '../service-refusal';
import type { TaskRecord } from './records';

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

/** Responde pela tarefa quem é a pessoa dela, quem tem o papel dela agora ou qualquer membro, na sem responsável. */
export function isEligible(task: TaskRecord, caller: TaskCaller): boolean {
  const { assignee } = task;
  if (assignee.kind === 'person') {
    return assignee.id === caller.personId;
  }
  if (assignee.kind === 'role') {
    return caller.roles.has(assignee.id);
  }
  return true;
}

/** Vê a tarefa quem responde por ela ou quem distribui as tarefas (`tasks:assign`). */
export function isVisible(task: TaskRecord, caller: TaskCaller): boolean {
  return caller.permissions.has(ASSIGN_TASKS) || isEligible(task, caller);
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

/** Quem age responde pela tarefa, livre ou assumida por ele. */
function requireAssignee(task: TaskRecord, by: TaskCaller): void {
  if (!isEligible(task, by)) {
    refuseNotAssignee('Você não responde por esta tarefa.');
  }
  if (task.claim !== null && task.claim.personId !== by.personId) {
    refuseNotAssignee('Outra pessoa já assumiu esta tarefa.');
  }
}

/**
 * A tarefa recebe agora a decisão ou o arquivo dela, na ordem do serviço: o estado final ou decidido, o prazo vencido,
 * quem responde por ela (sem `by`, o `board` já conferiu) e a pausa.
 */
export function requireAccepting(task: TaskRecord, by?: TaskCaller): void {
  requireActionable(task);
  requireNotDue(task);
  if (by !== undefined) {
    requireAssignee(task, by);
  }
  if (task.state === 'blocked') {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'run_paused',
      message: `A execução da etapa ${task.stepName} está pausada: retome-a para decidir.`,
    });
  }
}
