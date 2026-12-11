import { finishDelegatedChild } from '../board-service/run-reactions';
import { ServiceRefusal } from '../service-refusal';
import type {
  DecisionAction,
  DecisionRecord,
  FieldRecord,
  JsonObject,
  TaskRecord,
} from './records';
import { resolveStep } from './run-flow';
import { keepDecidedData } from './step-data';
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
  return value !== undefined && value !== null && value !== false;
}

interface DecisionCheck {
  readonly task: TaskRecord;
  readonly asked: DecisionAsked;
}

function missingFields({ task, asked }: DecisionCheck): FieldRecord[] {
  return task.fields.filter(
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

/** As recusas do `task` à decisão: o estado da tarefa, a ação que não cabe na etapa e os campos obrigatórios. */
function requireDecidable(check: DecisionCheck): void {
  const { task, asked } = check;
  if (task.state === 'blocked') {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'run_paused',
      message: `A execução da etapa ${task.stepName} está pausada: retome-a para decidir.`,
    });
  }
  if (task.state !== 'open') {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'task_closed',
      message: `A etapa ${task.stepName} já foi decidida ou fechada.`,
    });
  }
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
}

function keepsStepOpen({ task, asked }: DecisionCheck): boolean {
  const raised = task.exceptions.find((item) => item.id === asked.exception);
  return asked.action === 'raise' && raised?.interrupting === false;
}

/**
 * A decisão de uma tarefa, como o `task` a grava: a tarefa fica decidida, o card filho que executava a etapa perde o
 * elo (e vai à conclusão com a etapa resolvida), e a execução anda. A exceção que não interrompe deixa a etapa aberta.
 */
export function decideTask({
  world,
  taskId,
  asked,
}: DecideParams): DecisionReceipt {
  const task = world.task(taskId);
  requireDecidable({ task, asked });
  const decision: DecisionRecord = {
    action: asked.action,
    exits: [...asked.exits],
    values: { ...asked.values },
    note: asked.note,
    exception: asked.exception,
    decidedBy: world.actor,
    decidedAt: new Date().toISOString(),
  };
  if (keepsStepOpen({ task, asked })) {
    return { taskId, state: 'open', decision, delivery: 'pending' };
  }
  const decided = world.saveTask({
    ...task,
    state: 'decided',
    decision,
    rejection: null,
  });
  finishDelegatedChild({
    world: world.board,
    taskId,
    resolved: asked.action !== 'raise',
  });
  const withData = keepDecidedData({
    world,
    run: world.run(decided.runId),
    task: decided,
    asked,
  });
  resolveStep({
    world,
    run: withData,
    task: decided,
    exits: exitsOf(asked),
  });
  return { taskId, state: 'decided', decision, delivery: 'pending' };
}
