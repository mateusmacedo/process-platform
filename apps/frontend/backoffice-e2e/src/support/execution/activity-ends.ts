import { openActivity } from './activity-opening';
import { activityOfBlock, resultFieldsOf } from './activity-types';
import { keepCompensable } from './cancellation';
import { openIncident } from './incidents';
import type {
  ActivationRecord,
  ActivityIncidentCause,
  DataValue,
  IncidentCause,
  IncidentDetailRecord,
  IncidentRecord,
  JsonObject,
  RunRecord,
} from './records';
import { isDataValue, saveStepData } from './step-data';
import { documentOf, type RunAt } from './task-opening';
import { leaveActivation, resolveWait } from './waits';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';
const COMPLETED_EXIT = 'out';
const FIRST_ATTEMPT = 1;
/** O resumo que o `run` grava quando o worker não manda um. */
const DEFAULT_SUMMARY = 'Atividade concluída';

/** A atividade em curso numa execução. */
export interface ActivityAt {
  readonly runId: string;
  readonly activationId: string;
}

export interface ActivityCompletion extends ActivityAt {
  /** A saída da atividade, pelo nome da propriedade, como o worker a devolve. */
  readonly output: JsonObject;
  /** O resumo do efeito, como "HTTP 201"; sem ele, o do `run`. */
  readonly summary?: string;
}

export interface ActivityFailure extends ActivityAt {
  /** `activity-failed`: o worker desistiu; `uncertain-effect`: não se sabe se o efeito aconteceu. */
  readonly cause: ActivityIncidentCause;
  readonly detail: IncidentDetailRecord;
  /** A versão tem eventos de erro: o efeito incerto ganha a resolução `fail`. */
  readonly acceptsFailure?: boolean;
}

/** Por que a etapa da atividade saiu: foi interrompida, ou o caminho dela terminou. */
export type ActivityWithdrawalReason = 'interrupted' | 'path_ended';

export interface ActivityWithdrawal extends ActivityAt {
  readonly reason: ActivityWithdrawalReason;
}

/** O mundo do `run` simulado, que o motor recebe junto do pedido do teste. */
export interface WorldAt {
  readonly world: ExecutionWorld;
}

function runningActivity({
  world,
  runId,
  activationId,
}: ActivityAt & WorldAt): ActivationRecord {
  const found = world
    .run(runId)
    .activations.find(
      (candidate) =>
        candidate.activationId === activationId &&
        candidate.waiting === 'activity',
    );
  if (found === undefined) {
    throw new Error(
      `A execução ${runId} não tem a atividade ${activationId} em curso.`,
    );
  }
  return found;
}

interface ActivityResult extends RunAt {
  readonly activation: ActivationRecord;
  readonly values: JsonObject;
  readonly note: string | null;
}

/**
 * Os valores do resultado nos dados da etapa, pelo nome da propriedade (a chave do campo do resultado, que as etapas
 * seguintes leem em `etapas.<bloco>.<campo>`), e a etapa concluída na lista da compensação.
 */
function keepActivityResult({
  world,
  run,
  activation,
  values,
  note,
}: ActivityResult): RunRecord {
  const kept: Record<string, DataValue> = {};
  for (const [key, value] of Object.entries(values)) {
    if (isDataValue(value)) {
      kept[key] = value;
    }
  }
  const withData = saveStepData({
    world,
    run,
    step: activation.step,
    stepData: { values: kept, exit: null, note, inputs: {} },
  });
  return keepCompensable({ world, run: withData, task: activation });
}

/**
 * O worker devolveu a saída: `run.activity-completed.v1` com o resumo do efeito, a saída nos dados da etapa, a etapa na
 * compensação e a execução anda, como o `run` a projeta (sem `run.step-decided.v1`).
 */
export function completeActivity(
  completion: ActivityCompletion & WorldAt,
): void {
  const { world, runId, output, summary = DEFAULT_SUMMARY } = completion;
  const activation = runningActivity(completion);
  const run = world.run(runId);
  world.record({
    run,
    type: 'run.activity-completed.v1',
    body: {
      runId,
      activationId: activation.activationId,
      step: activation.step,
      stepName: activation.stepName,
      activityTitle: activation.activityTitle ?? null,
      summary,
    },
    actor: SYSTEM_ACTOR,
  });
  const concluded = keepActivityResult({
    world,
    run,
    activation,
    values: output,
    note: null,
  });
  leaveActivation({
    world,
    run: concluded,
    activationId: activation.activationId,
  });
}

/**
 * A atividade parou sem resultado: a etapa para num incidente com o motivo, e o formulário do `confirm` tem um campo
 * por propriedade da saída da atividade, sem valores iniciais.
 */
export function failActivity(
  failure: ActivityFailure & WorldAt,
): IncidentRecord {
  const { world, runId, cause, detail, acceptsFailure } = failure;
  const activation = runningActivity(failure);
  const run = world.run(runId);
  const { type } = activityOfBlock({
    document: documentOf({ world, run }),
    step: activation.step,
  });
  return openIncident({
    world,
    run,
    activation,
    cause,
    detail,
    acceptsFailure,
    form: {
      resolution: 'complete',
      choices: [],
      fields: resultFieldsOf(type),
      initialValues: {},
    },
  });
}

/**
 * A etapa da atividade saiu por outro caminho: `run.activity-withdrawn.v1` e a ativação sai sem cancelar a atividade,
 * porque cancelar não desfaz um efeito que já saiu; o fim tardio dela não muda mais a execução, que anda.
 */
export function withdrawActivity(
  withdrawal: ActivityWithdrawal & WorldAt,
): void {
  const { world, runId, reason } = withdrawal;
  const activation = runningActivity(withdrawal);
  const run = world.run(runId);
  world.record({
    run,
    type: 'run.activity-withdrawn.v1',
    body: { runId, activationId: activation.activationId, reason },
    actor: SYSTEM_ACTOR,
  });
  leaveActivation({ world, run, activationId: activation.activationId });
}

/** As origens que vêm da atividade automática, que o `retry` e o `confirm` tratam aqui. */
export function comesFromActivity(
  cause: IncidentCause,
): cause is ActivityIncidentCause {
  return cause === 'activity-failed' || cause === 'uncertain-effect';
}

export interface ActivityIncidentApplying extends RunAt {
  readonly incident: IncidentRecord;
}

function parkedActivation({
  run,
  incident,
}: ActivityIncidentApplying): ActivationRecord {
  const found = run.activations.find(
    (candidate) => candidate.activationId === incident.activationId,
  );
  if (found === undefined) {
    throw new Error(
      `A execução ${run.runId} não tem a ativação do incidente ${incident.incidentId}.`,
    );
  }
  return found;
}

/** `retry` da atividade: a etapa abre numa ativação nova, com a tentativa seguinte na chave do efeito. */
export function retryActivity(applying: ActivityIncidentApplying): void {
  const { world, run, incident } = applying;
  const parked = parkedActivation(applying);
  const opened = openActivity({
    world,
    run,
    scripted: { step: incident.step, wait: { kind: 'activity' } },
    attempt: (parked.attempt ?? FIRST_ATTEMPT) + 1,
  });
  const current = world.run(run.runId);
  world.saveRun({
    ...current,
    activations: current.activations.map((candidate) =>
      candidate.activationId === incident.activationId ? opened : candidate,
    ),
  });
}

export interface ActivityConfirmation extends ActivityIncidentApplying {
  readonly values: JsonObject;
  readonly note: string | null;
}

/** `confirm` da atividade: a etapa conclui com os valores do resultado que a pessoa informou, e a execução anda. */
export function confirmActivity(confirmation: ActivityConfirmation): void {
  const { world, run, values, note } = confirmation;
  const parked = parkedActivation(confirmation);
  const concluded = keepActivityResult({
    world,
    run,
    activation: parked,
    values,
    note,
  });
  resolveWait({
    world,
    run: concluded,
    activation: parked,
    exits: [COMPLETED_EXIT],
  });
}
