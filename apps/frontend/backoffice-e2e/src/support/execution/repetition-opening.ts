import { scriptedStep } from './collections';
import { openIncident } from './incidents';
import type { ActivationRecord, IncidentRecord } from './records';
import { saveRepetition } from './repetition-answers';
import type {
  RepetitionMode,
  RepetitionRecord,
  ScriptedRepetition,
} from './repetition-records';
import { stepNameOf } from './step-forms';
import { nodeAt, type StepFormParams } from './step-graph';
import {
  documentOf,
  openTask,
  type RunAt,
  type StepOpening,
} from './task-opening';

const SYSTEM_ACTOR = 'system';
const INPUT_ERROR = 'repetition_input_error';

interface DrawnRepetition {
  readonly mode?: unknown;
  readonly maxConcurrency?: unknown;
}

interface RepetitionPace {
  readonly mode: RepetitionMode;
  /** Quantas instâncias ficam abertas ao mesmo tempo. */
  readonly ceiling: number;
}

/** O modo e o teto do bloco publicado; ao mesmo tempo e sem teto, todas abrem de uma vez. */
function paceOf(params: StepFormParams): RepetitionPace {
  const { repetition } = nodeAt(params).node.data;
  if (typeof repetition !== 'object' || repetition === null) {
    throw new Error(
      `O roteiro do e2e repete a etapa ${params.step}, que não se repete no desenho.`,
    );
  }
  const { mode, maxConcurrency } = repetition as DrawnRepetition;
  if (mode === 'sequential') {
    return { mode, ceiling: 1 };
  }
  return {
    mode: 'parallel',
    ceiling:
      typeof maxConcurrency === 'number'
        ? maxConcurrency
        : Number.POSITIVE_INFINITY,
  };
}

/** A repetição do roteiro, que diz ao menos uma instância: a origem vazia não é simulada. */
export function scriptedRepetitionOf({
  scripted,
}: StepOpening): ScriptedRepetition {
  const { step, repetition } = scripted;
  if (repetition === undefined || repetition.instances.length === 0) {
    throw new Error(
      `O roteiro do e2e não diz as instâncias da repetição de ${step}.`,
    );
  }
  return repetition;
}

export interface InstanceOpening extends StepOpening {
  readonly state: RepetitionRecord;
  /** A posição da instância, a partir de zero. */
  readonly index: number;
}

/** A tarefa de uma instância, com o número dela, o item e, na origem por candidato, só o candidato dela. */
export function openInstance(opening: InstanceOpening): ActivationRecord {
  const { world, run, scripted, state, index } = opening;
  const instance = scriptedRepetitionOf(opening).instances[index];
  return openTask({
    world,
    run: world.run(run.runId),
    scripted: {
      ...scripted,
      assignee: instance.candidate ?? scripted.assignee,
      initialValues: instance.initialValues ?? scripted.initialValues,
    },
    repetition: {
      mode: state.mode,
      loopCounter: index + 1,
      instancesToGenerate: state.total,
      item: instance.item,
    },
  });
}

/** A origem calculada: a linha do tempo diz quantas instâncias a etapa abre, e as primeiras abrem até o teto. */
function startRepetition(opening: StepOpening): readonly ActivationRecord[] {
  const { world, run, scripted } = opening;
  const { step } = scripted;
  const { instances } = scriptedRepetitionOf(opening);
  const total = instances.length;
  const drawn = { document: documentOf({ world, run }), step };
  const { mode, ceiling } = paceOf(drawn);
  world.record({
    run,
    type: 'run.repetition-started.v1',
    body: {
      step,
      stepName: stepNameOf(drawn),
      mode,
      instancesToGenerate: total,
    },
    actor: SYSTEM_ACTOR,
  });
  const state: RepetitionRecord = {
    mode,
    total,
    opened: Math.min(ceiling, total),
    completed: 0,
    terminated: 0,
    answers: Array.from(instances, () => null),
  };
  saveRepetition({ world, run, step, repetition: state });
  const activations: ActivationRecord[] = [];
  for (let index = 0; index < state.opened; index += 1) {
    activations.push(openInstance({ ...opening, state, index }));
  }
  return activations;
}

interface SourceFailure extends StepOpening {
  readonly message: string;
}

/** A origem que não se calculou: nenhuma instância abre, e a etapa espera a intervenção `repetition-input`. */
function parkOnSource({
  world,
  run,
  scripted,
  message,
}: SourceFailure): ActivationRecord {
  const { step } = scripted;
  const activation: ActivationRecord = {
    activationId: `activation-${world.nextNumber()}`,
    taskId: null,
    step,
    stepName: stepNameOf({ document: documentOf({ world, run }), step }),
    waiting: 'incident',
    milestone: null,
  };
  const { incidentId } = openIncident({
    world,
    run,
    activation,
    cause: 'repetition-input',
    detail: { code: INPUT_ERROR, message },
  });
  return { ...activation, incidentId };
}

/** O que a etapa que se repete abre na chegada: as primeiras instâncias ou, com a origem em falha, a intervenção. */
export function openRepetition(
  opening: StepOpening,
): readonly ActivationRecord[] {
  const { failure } = scriptedRepetitionOf(opening);
  return failure === undefined
    ? startRepetition(opening)
    : [parkOnSource({ ...opening, message: failure })];
}

export interface SourceRetry extends RunAt {
  readonly incident: IncidentRecord;
}

/** `retry` da origem que não se calculou: ela é calculada de novo, e as instâncias abrem no lugar da etapa parada. */
export function retryRepetition({ world, run, incident }: SourceRetry): void {
  const { activationId, step } = incident;
  const scripted = scriptedStep({ world, run, step });
  const opened = startRepetition({ world, run, scripted });
  const current = world.run(run.runId);
  const others = current.activations.filter(
    (candidate) => candidate.activationId !== activationId,
  );
  world.saveRun({ ...current, activations: [...others, ...opened] });
}
