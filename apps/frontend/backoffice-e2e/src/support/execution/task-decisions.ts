import { finishDelegatedChild } from '../board-service/run-reactions';
import { ServiceRefusal } from '../service-refusal';
import { completeAdHoc } from './ad-hoc-activities';
import { completeCompensation, keepCompensable } from './cancellation';
import { keepDecision } from './decision-keeping';
import { checkDecidedFields } from './field-checks';
import { shownFieldsOf, shownValuesOf } from './field-visibility';
import type {
  DecisionAction,
  DecisionRecord,
  FieldRecord,
  JsonObject,
  RunRecord,
  TaskRecord,
} from './records';
import { resolveStep } from './run-entries';
import { withFileReferences } from './task-files';
import { requireAccepting, type TaskCaller } from './task-rules';
import type { ExecutionWorld } from './world';

const BAD_REQUEST = 400;
const CONFLICT = 409;
const COMPLETED_EXIT = 'out';
const ACTIONS: readonly DecisionAction[] = ['complete', 'choose', 'raise'];

/** O que a pessoa pediu na decisão, no formato do `DecisionRequest` do `task`. */
export interface DecisionAsked {
  readonly action: DecisionAction;
  readonly exits: readonly string[];
  readonly values: JsonObject;
  readonly note: string | null;
  readonly exception: string | null;
}

/** O recibo da decisão, como o `task` o devolve: decidida, ou ainda aberta depois da exceção que não interrompe. */
export interface DecisionReceipt {
  readonly taskId: string;
  readonly state: 'decided' | 'open';
  readonly decision: DecisionRecord;
  readonly delivery: 'pending';
}

function textsOf(value: unknown): string[] {
  return Array.isArray(value) ? value.map(String) : [];
}

function textOrNull(value: unknown): string | null {
  return typeof value === 'string' && value.trim() !== '' ? value : null;
}

/** Lê o corpo do pedido; o contrato já conferiu o formato. */
export function decisionAskedOf(body: unknown): DecisionAsked {
  const fields = (body ?? {}) as JsonObject;
  const action =
    ACTIONS.find((candidate) => candidate === fields.action) ?? 'complete';
  const values =
    typeof fields.values === 'object' && fields.values !== null
      ? (fields.values as JsonObject)
      : {};
  return {
    action,
    exits: textsOf(fields.exits),
    values,
    note: textOrNull(fields.note),
    exception: textOrNull(fields.exception),
  };
}

function refuseInput(message: string): never {
  throw new ServiceRefusal({
    status: BAD_REQUEST,
    code: 'invalid_input',
    message,
  });
}

function isFilled(value: unknown): boolean {
  if (typeof value === 'string') {
    return value.trim() !== '';
  }
  if (Array.isArray(value)) {
    return value.length > 0;
  }
  return value !== undefined && value !== null && value !== false;
}

interface DecisionCheck {
  readonly task: TaskRecord;
  readonly asked: DecisionAsked;
}

function missingFields({ task, asked }: DecisionCheck): FieldRecord[] {
  const shown = shownFieldsOf({ fields: task.fields, values: asked.values });
  return shown.filter(
    (field) => field.required && !isFilled(asked.values[field.id]),
  );
}

function requireChoice({ task, asked }: DecisionCheck): void {
  const known = new Set(task.choices.map((choice) => choice.id));
  const single = task.nodeKind !== 'inclusive-split';
  const valid =
    asked.exits.length > 0 &&
    asked.exits.every((exit) => known.has(exit)) &&
    (!single || asked.exits.length === 1);
  if (!valid) {
    refuseInput('Escolha um caminho da etapa.');
  }
}

/**
 * As recusas do `task` à decisão, na ordem do serviço: primeiro o que impede qualquer ação na tarefa, depois a ação que
 * não cabe na etapa e os campos obrigatórios.
 */
function requireDecidable(check: DecisionCheck, by?: TaskCaller): void {
  const { task, asked } = check;
  requireAccepting(task, by);
  if (asked.action === 'raise') {
    const known = task.exceptions.some((item) => item.id === asked.exception);
    if (!known) {
      refuseInput('Escolha uma exceção da etapa.');
    }
    return;
  }
  if (asked.action !== task.resolution) {
    refuseInput('A ação não serve para esta etapa.');
  }
  if (asked.action === 'choose') {
    requireChoice(check);
  }
  const missing = missingFields(check);
  if (missing.length > 0) {
    const labels = missing.map((field) => field.label).join(', ');
    refuseInput(`Preencha os campos obrigatórios: ${labels}.`);
  }
}

interface RunDecision {
  readonly run: RunRecord;
  readonly task: TaskRecord;
}

/**
 * Com a execução em cancelamento, o motor só aceita a decisão da compensação aberta; a de qualquer outra tarefa sai
 * `run_closed` ("A execução está sendo cancelada.").
 */
function requireRunDecides({ run, task }: RunDecision): void {
  if (run.lifecycle === 'cancelling' && task.nodeKind !== 'compensation') {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'run_closed',
      message: 'A execução está sendo cancelada.',
    });
  }
}

function exitsOf(asked: DecisionAsked): readonly string[] {
  if (asked.action === 'complete') {
    return [COMPLETED_EXIT];
  }
  if (asked.action === 'raise') {
    return asked.exception === null ? [] : [asked.exception];
  }
  return asked.exits;
}

export interface DecideParams {
  readonly world: ExecutionWorld;
  readonly taskId: string;
  readonly asked: DecisionAsked;
  /**
   * A pessoa que decide pela API, conferida como o `task` confere; sem ela, o caminho do card filho, em que o `board`
   * já conferiu a permissão.
   */
  readonly by?: TaskCaller;
}

function keepsStepOpen({ task, asked }: DecisionCheck): boolean {
  const raised = task.exceptions.find((item) => item.id === asked.exception);
  return asked.action === 'raise' && raised?.interrupting === false;
}

interface ClaimOnDecision {
  readonly task: TaskRecord;
  readonly decidedBy: string;
  readonly decidedAt: string;
}

/** Decidir assume a tarefa: quem já a tinha assumido guarda o instante em que assumiu. */
function claimOf({
  task,
  decidedBy,
  decidedAt,
}: ClaimOnDecision): TaskRecord['claim'] {
  if (task.claim?.personId === decidedBy) {
    return task.claim;
  }
  return { personId: decidedBy, claimedAt: decidedAt };
}

interface RequestedDecision extends DecisionCheck {
  readonly world: ExecutionWorld;
}

/** O pedido com a referência dos arquivos e sem os valores dos campos ocultos. */
function resolvedValues({
  world,
  task,
  asked,
}: RequestedDecision): DecisionAsked {
  const sent = withFileReferences({ world, task, values: asked.values });
  const values = shownValuesOf({ fields: task.fields, values: sent });
  return { ...asked, values };
}

/**
 * A decisão de uma tarefa, como o `task` a grava: a tarefa fica decidida e assumida por quem decidiu, o card filho que
 * executava a etapa perde o elo (e vai à conclusão com a etapa resolvida), e a execução anda. A exceção que não
 * interrompe deixa a etapa aberta, assumida por quem a acionou.
 */
export function decideTask({
  world,
  taskId,
  asked: requested,
  by,
}: DecideParams): DecisionReceipt {
  const task = world.task(taskId);
  const asked = resolvedValues({ world, task, asked: requested });
  requireDecidable({ task, asked }, by);
  requireRunDecides({ run: world.run(task.runId), task });
  const uncheckedFields =
    asked.action === 'raise'
      ? []
      : checkDecidedFields({ world, task, values: asked.values });
  const decidedBy = by?.personId ?? world.actor;
  const decidedAt = new Date().toISOString();
  const decision: DecisionRecord = {
    action: asked.action,
    exits: [...asked.exits],
    values: asked.values,
    note: asked.note,
    exception: asked.exception,
    decidedBy,
    decidedAt,
    ...(uncheckedFields.length === 0 ? {} : { uncheckedFields }),
  };
  const claim = claimOf({ task, decidedBy, decidedAt });
  if (keepsStepOpen({ task, asked })) {
    world.saveTask({ ...task, claim });
    return { taskId, state: 'open', decision, delivery: 'pending' };
  }
  const decided = world.saveTask({
    ...task,
    state: 'decided',
    decision,
    rejection: null,
    claim,
  });
  finishDelegatedChild({
    world: world.board,
    taskId,
    resolved: asked.action !== 'raise',
  });
  const run = world.run(decided.runId);
  if (decided.nodeKind === 'compensation') {
    completeCompensation({ world, run, task: decided });
    return { taskId, state: 'decided', decision, delivery: 'pending' };
  }
  if (decided.nodeKind === 'ad-hoc') {
    completeAdHoc({ world, run, task: decided });
    return { taskId, state: 'decided', decision, delivery: 'pending' };
  }
  const withData = keepDecision({
    world,
    run,
    task: decided,
    asked,
    uncheckedFields,
  });
  const concluded =
    asked.action === 'raise'
      ? withData
      : keepCompensable({ world, run: withData, task: decided });
  resolveStep({
    world,
    run: concluded,
    task: decided,
    exits: exitsOf(asked),
  });
  return { taskId, state: 'decided', decision, delivery: 'pending' };
}
