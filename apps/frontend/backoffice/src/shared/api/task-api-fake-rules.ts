import type { GroupReference } from './access-contract';
import { type ApiFailure, failed, kindOfStatus } from './api-result';
import type { ProblemField } from './problem';
import type {
  TaskAssignment,
  TaskDecision,
  TaskPrioritization,
  TasksListing,
} from './task-api';
import { withoutProcessData } from './task-api-fake-brief';
import type { TaskActivityState } from './task-attributes-contract';
import type { TaskCandidate } from './task-candidates-contract';
import type {
  DecisionReceipt,
  TaskData,
  TaskDecisionData,
  TaskState,
} from './task-contract';

/** Quando o falso grava a decisão e quando a tarefa é assumida. */
export const FAKE_DECIDED_AT = '2026-12-10T12:00:00.000Z';
export const FAKE_CLAIMED_AT = '2026-12-10T11:00:00.000Z';

/**
 * Quem chama o falso, como o `task` o vê: a pessoa, os papéis e os agrupamentos dela no workspace e se ela distribui as
 * tarefas (`tasks:assign`). O padrão é a pessoa do painel de teste, sem papéis nem agrupamentos, que distribui as
 * tarefas e por isso vê todas.
 */
export interface FakeCaller {
  readonly personId: string;
  readonly roles: readonly string[];
  /** Os grupos, os cargos e as unidades em que a pessoa está; sem a lista, nenhum. */
  readonly groups?: readonly GroupReference[];
  readonly assigns: boolean;
}

export const FAKE_CALLER: FakeCaller = {
  personId: 'person-1',
  roles: [],
  assigns: true,
};

/** O estado do ciclo de vida que o `task` tira do estado da tarefa. */
export const ACTIVITY_STATES: Readonly<Record<TaskState, TaskActivityState>> = {
  open: 'active',
  blocked: 'active',
  decided: 'completed',
  superseded: 'terminated',
  closed: 'terminated',
  expired: 'terminated',
};

export interface TaskRefusalParams {
  readonly status: number;
  readonly code: string;
  /** O motivo que o serviço escreveu; sem ele, o próprio `code`. */
  readonly title?: string;
  /** O que o serviço recusou, item a item, quando ele o lista. */
  readonly fields?: readonly ProblemField[];
}

/** Uma recusa do `task` com o `code` e o status dados. */
export function taskRefusal(params: TaskRefusalParams): ApiFailure {
  const { status, code, title = code, fields } = params;
  return failed({
    kind: kindOfStatus(status),
    status,
    problem: { type: code, title, status, fields },
  });
}

export const NOT_FOUND = taskRefusal({ status: 404, code: 'not_found' });

export const STALE_REVISION = taskRefusal({
  status: 412,
  code: 'precondition_failed',
});

export interface CallerParams {
  readonly task: TaskData;
  readonly caller: FakeCaller;
}

interface CandidateParams {
  readonly candidate: TaskCandidate;
  readonly caller: FakeCaller;
}

/** Quem chama é a pessoa indicada, tem o papel, está no agrupamento, ou a tarefa é de qualquer membro. */
function admits({ candidate, caller }: CandidateParams): boolean {
  const { kind, id } = candidate;
  if (kind === 'anyone') {
    return true;
  }
  if (kind === 'person') {
    return id === caller.personId;
  }
  if (kind === 'role') {
    return id !== null && caller.roles.includes(id);
  }
  const groups = caller.groups ?? [];
  return groups.some((group) => group.kind === kind && group.id === id);
}

/** A regra do `task`: responde pela tarefa quem é um dos candidatos dela. */
export function isEligible({ task, caller }: CallerParams): boolean {
  return task.candidates.some((candidate) => admits({ candidate, caller }));
}

/** A tarefa como o `task` a devolve a quem chama, com a conta de quem responde por ela. */
export function seenBy(params: CallerParams): TaskData {
  return { ...params.task, eligible: isEligible(params) };
}

/** Vê a tarefa quem responde por ela ou quem distribui as tarefas. */
export function isVisible(params: CallerParams): boolean {
  return params.caller.assigns || isEligible(params);
}

export interface MatchParams {
  readonly task: TaskData;
  readonly listing: Pick<TasksListing, 'state' | 'boardId'>;
}

export function matches({ task, listing }: MatchParams): boolean {
  if (listing.state && task.state !== listing.state) {
    return false;
  }
  return !listing.boardId || task.boardId === listing.boardId;
}

const FINAL_STATES: ReadonlySet<TaskState> = new Set([
  'superseded',
  'closed',
  'expired',
]);

/** A recusa de quem pede ação sobre uma tarefa que já terminou, pelo estado dela. */
function endedRefusal(state: TaskState): ApiFailure {
  if (state === 'superseded') {
    return taskRefusal({ status: 409, code: 'task_superseded' });
  }
  if (state === 'expired') {
    return taskRefusal({ status: 409, code: 'task_expired' });
  }
  return taskRefusal({ status: 409, code: 'task_closed' });
}

function isActionable(state: TaskState): boolean {
  return !FINAL_STATES.has(state) && state !== 'decided';
}

/** Quem pede, a hora e os membros do workspace, com que cada regra confere o pedido. */
export interface RuleContext {
  readonly caller: FakeCaller;
  readonly now: Date;
  /** As pessoas que participam do workspace; sem a lista, toda pessoa participa. */
  readonly members?: readonly string[];
}

/** O que a regra devolve: a tarefa como fica e a resposta do serviço, ou a recusa. */
export type TaskChange<T> =
  | { readonly ok: true; readonly task: TaskData; readonly response: T }
  | ApiFailure;

interface ChangedParams<T> {
  readonly task: TaskData;
  readonly response: T;
}

function changed<T>({ task, response }: ChangedParams<T>): TaskChange<T> {
  return { ok: true, task, response };
}

/** A tarefa que quem chama vê e o contexto do pedido, que toda regra recebe. */
export interface RuleParams {
  readonly task: TaskData;
  readonly context: RuleContext;
}

interface ActionRefusalParams extends RuleParams {
  /** O `code` de quem não responde pela tarefa: `not_eligible` ao assumir, `not_assignee` ao decidir. */
  readonly notEligible: string;
}

/** O que impede a pessoa de agir sobre a tarefa: estado, prazo e quem responde, nessa ordem. */
function actionRefusal(params: ActionRefusalParams): ApiFailure | undefined {
  const { task, context, notEligible } = params;
  if (!isActionable(task.state)) {
    return endedRefusal(task.state);
  }
  if (task.dueAt !== null && new Date(task.dueAt) <= context.now) {
    return taskRefusal({ status: 409, code: 'task_expired' });
  }
  if (!isEligible({ task, caller: context.caller })) {
    return taskRefusal({ status: 403, code: notEligible });
  }
  return undefined;
}

function isHeldByOther({ task, context }: RuleParams): boolean {
  return task.claim !== null && task.claim.personId !== context.caller.personId;
}

interface DecideParams extends RuleParams {
  readonly decision: TaskDecision;
}

function decisionOf({ decision, context }: DecideParams): TaskDecisionData {
  return {
    action: decision.action,
    exits: decision.exits ?? [],
    values: decision.values ?? {},
    note: decision.note ?? null,
    exception: decision.exception ?? null,
    decidedBy: context.caller.personId,
    decidedAt: FAKE_DECIDED_AT,
  };
}

/**
 * Decide a tarefa como o `task`: recusa a que terminou, a vencida, a de quem não responde, a que está com outra pessoa
 * e a bloqueada pela pausa; decidir assume a tarefa, e a exceção que não interrompe deixa a etapa aberta.
 */
export function decided(params: DecideParams): TaskChange<DecisionReceipt> {
  const { task, context, decision } = params;
  const refused = actionRefusal({ ...params, notEligible: 'not_assignee' });
  if (refused !== undefined) {
    return refused;
  }
  if (isHeldByOther(params)) {
    return taskRefusal({ status: 403, code: 'not_assignee' });
  }
  if (task.state === 'blocked') {
    return taskRefusal({ status: 409, code: 'run_paused' });
  }
  const decisionData = decisionOf(params);
  const claim = {
    personId: context.caller.personId,
    claimedAt: FAKE_DECIDED_AT,
  };
  const raised = task.exceptions.find(
    (exception) => exception.id === decision.exception,
  );
  const keepsOpen =
    decision.action === 'raise' && raised?.interrupting === false;
  const state = keepsOpen ? 'open' : 'decided';
  const held: TaskData = { ...task, claim, actualOwner: claim.personId };
  const next: TaskData = keepsOpen
    ? held
    : {
        ...held,
        state: 'decided',
        activityState: ACTIVITY_STATES.decided,
        decision: decisionData,
      };
  return changed({
    task: { ...next, revision: task.revision + 1 },
    response: { taskId: task.taskId, state, decision: decisionData },
  });
}

/** Assume a tarefa: a de outra pessoa recusa, e assumir de novo a própria não muda nada. */
export function claimed(params: RuleParams): TaskChange<TaskData> {
  const { task, context } = params;
  const refused = actionRefusal({ ...params, notEligible: 'not_eligible' });
  if (refused !== undefined) {
    return refused;
  }
  if (isHeldByOther(params)) {
    return taskRefusal({ status: 409, code: 'task_already_claimed' });
  }
  const claim = task.claim ?? {
    personId: context.caller.personId,
    claimedAt: FAKE_CLAIMED_AT,
  };
  const next: TaskData = {
    ...task,
    claim,
    actualOwner: claim.personId,
    revision: task.claim === null ? task.revision + 1 : task.revision,
  };
  return changed({ task: next, response: withoutProcessData(next) });
}

/** Devolve a tarefa: só quem a assumiu, e a que ninguém assumiu fica como está. */
export function released(params: RuleParams): TaskChange<TaskData> {
  const { task } = params;
  if (task.claim === null) {
    return changed({ task, response: withoutProcessData(task) });
  }
  if (isHeldByOther(params)) {
    return taskRefusal({ status: 403, code: 'not_assignee' });
  }
  if (!isActionable(task.state)) {
    return endedRefusal(task.state);
  }
  const next: TaskData = {
    ...task,
    claim: null,
    actualOwner: null,
    revision: task.revision + 1,
  };
  return changed({ task: next, response: withoutProcessData(next) });
}

interface AssignParams extends RuleParams {
  readonly assignment: TaskAssignment;
}

/** O que o `task` diz de cada pessoa indicada que não participa do workspace, pelo id dela. */
function outsidersOf({ assignment, context }: AssignParams): ProblemField[] {
  const { members } = context;
  const outsiders: ProblemField[] = [];
  if (members === undefined) {
    return outsiders;
  }
  for (const { kind, id } of assignment.candidates) {
    if (kind === 'person' && id !== null && !members.includes(id)) {
      outsiders.push({ name: id, message: 'Não participa deste espaço.' });
    }
  }
  return outsiders;
}

/** Troca os candidatos da tarefa que não terminou e a solta; toda pessoa indicada precisa participar do workspace. */
export function assigned(params: AssignParams): TaskChange<TaskData> {
  const { task, context, assignment } = params;
  if (FINAL_STATES.has(task.state)) {
    return endedRefusal(task.state);
  }
  const fields = outsidersOf(params);
  if (fields.length > 0) {
    return taskRefusal({ status: 422, code: 'assignee_not_member', fields });
  }
  const reassigned: TaskData = {
    ...task,
    candidates: assignment.candidates,
    claim: null,
    actualOwner: null,
    revision: task.revision + 1,
  };
  const next = seenBy({ task: reassigned, caller: context.caller });
  return changed({ task: next, response: withoutProcessData(next) });
}

interface PrioritizeParams extends RuleParams {
  readonly prioritization: TaskPrioritization;
}

/** Altera a prioridade da tarefa que não terminou, sem mexer nos candidatos nem em quem a assumiu. */
export function prioritized(params: PrioritizeParams): TaskChange<TaskData> {
  const { task, prioritization } = params;
  if (FINAL_STATES.has(task.state)) {
    return endedRefusal(task.state);
  }
  const next: TaskData = {
    ...task,
    priority: prioritization.priority,
    revision: task.revision + 1,
  };
  return changed({ task: next, response: withoutProcessData(next) });
}
