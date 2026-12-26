import { type ArmedBoundary, armedOn, levelsOf } from './boundary-listening';
import { catchesAnyError, errorRefsOf } from './boundary-triggers';
import type { BoundaryClockRecord, JsonObject, RunRecord } from './records';
import { openBeside } from './run-flow';
import type { ScriptStop } from './run-scripts';
import { stepNameOf } from './step-forms';
import { interruptStep } from './step-interruption';
import { documentOf, type RunAt } from './task-opening';
import { leaveActivation } from './waits';
import type { ExecutionWorld } from './world';

const SYSTEM_ACTOR = 'system';

/** O mundo do `run` simulado, que o motor recebe junto do pedido do teste. */
interface WorldAt {
  readonly world: ExecutionWorld;
}

export interface BoundaryFiring {
  readonly runId: string;
  /** O endereço da atividade em que a borda está presa: a etapa ou o bloco que a contém. */
  readonly step: string;
  /** O id da borda no desenho. */
  readonly boundary: string;
  /** As etapas do caminho a mais, só na borda que não interrompe; na que interrompe, abre a parada seguinte do roteiro. */
  readonly opens?: ScriptStop;
  /** O vencimento da próxima ocorrência, só na borda que se repete; sem ele, a borda não dispara mais. */
  readonly nextDueAt?: string;
}

interface ClockChange extends RunAt {
  readonly clock: BoundaryClockRecord;
  readonly nextDueAt?: string;
}

/** O relógio que disparou espera a ocorrência seguinte ou sai. */
function advanceClock({ world, run, clock, nextDueAt }: ClockChange): void {
  const others = (run.boundaryClocks ?? []).filter(
    (candidate) => candidate !== clock,
  );
  const following: readonly BoundaryClockRecord[] =
    nextDueAt === undefined
      ? []
      : [
          {
            ...clock,
            dueAt: nextDueAt,
            occurrence: (clock.occurrence ?? 1) + 1,
          },
        ];
  world.saveRun({ ...run, boundaryClocks: [...others, ...following] });
}

interface ArmedTimer extends ArmedBoundary {
  readonly clock: BoundaryClockRecord;
}

function armedTimer(firing: BoundaryFiring & WorldAt): ArmedTimer {
  const { world, runId, step, boundary } = firing;
  const run = world.run(runId);
  const armed = armedOn({ world, run, step }).find(
    ({ exception }) => exception.id === boundary,
  );
  if (armed?.clock === undefined) {
    throw new Error(
      `A execução ${runId} não tem o tempo da borda ${boundary} correndo na etapa ${step}.`,
    );
  }
  return { ...armed, clock: armed.clock };
}

/** Os itens do "para cada" que a interrupção deixa sem terminar. */
function unfinishedItems(run: RunRecord, step: string): number {
  const collection = run.collections?.[step];
  return collection === undefined
    ? 0
    : collection.items.length - collection.done;
}

/**
 * O tempo da borda venceu, e ela disparou na hora prevista (`run.boundary-triggered.v1`): a que interrompe tira a
 * atividade, e a execução anda; a que não interrompe deixa a atividade como está e abre as etapas do caminho dela ao lado.
 */
export function fireBoundary(firing: BoundaryFiring & WorldAt): void {
  const { world, runId, step, opens = [], nextDueAt } = firing;
  const { clock, exception } = armedTimer(firing);
  const { dueAt, occurrence } = clock;
  const { interrupting } = exception;
  const run = world.run(runId);
  world.record({
    run,
    type: 'run.boundary-triggered.v1',
    body: {
      runId,
      step,
      stepName: stepNameOf({ document: documentOf({ world, run }), step }),
      exception: exception.id,
      exceptionName: exception.name,
      trigger: 'timer',
      interrupting,
      dueAt,
      firedAt: dueAt,
      cancelledItems: interrupting ? unfinishedItems(run, step) : 0,
      ...(occurrence === undefined ? {} : { occurrence }),
    },
    actor: SYSTEM_ACTOR,
  });
  advanceClock({ world, run, clock, nextDueAt });
  if (interrupting) {
    interruptStep({ world, runId, step, exception, trigger: 'timer' });
  } else {
    openBeside({ world, run: world.run(runId), entries: opens });
  }
}

export interface ThrownFailure {
  readonly runId: string;
  readonly activationId: string;
  /** O código com que o worker desistiu, que vira o código do erro. */
  readonly errorCode: string;
}

interface Capture {
  readonly armed: ArmedBoundary;
  readonly anyCode: boolean;
}

interface CaptureSearch extends RunAt {
  readonly step: string;
  readonly errorCode: string;
}

interface DeclaredError {
  readonly id?: unknown;
  readonly errorCode?: unknown;
}

function errorsOf(document: JsonObject): readonly DeclaredError[] {
  const { errors } = (document.declarations ?? {}) as JsonObject;
  return Array.isArray(errors) ? errors : [];
}

/**
 * A borda que captura o erro: a do nível mais próximo da atividade e, no mesmo nível, a que aponta o código antes da que
 * aceita qualquer um. Só a que interrompe captura.
 */
function captureOf(search: CaptureSearch): Capture | undefined {
  const { world, run, step, errorCode } = search;
  const matching = errorsOf(documentOf({ world, run }))
    .filter((error) => error.errorCode === errorCode)
    .map(({ id }) => id);
  for (const level of levelsOf(step)) {
    const catching = armedOn({ world, run, step: level }).filter(
      ({ trigger, exception }) => trigger === 'error' && exception.interrupting,
    );
    const specific = catching.find(({ node }) =>
      errorRefsOf(node).some((ref) => matching.includes(ref)),
    );
    const armed =
      specific ?? catching.find(({ node }) => catchesAnyError(node));
    if (armed !== undefined) {
      return { armed, anyCode: specific === undefined };
    }
  }
  return undefined;
}

/**
 * A atividade automática desistiu com um código que uma borda captura: o erro lançado e o capturado ficam na linha do
 * tempo, sem incidente, e a execução segue pela borda, que é a parada seguinte do roteiro.
 *
 * NOTE: a falha que nenhuma borda captura abre o incidente, e o teste a pede por `runs.activities.fail`.
 */
export function throwFailure(failure: ThrownFailure & WorldAt): void {
  const { world, runId, activationId, errorCode } = failure;
  const run = world.run(runId);
  const activation = run.activations.find(
    (candidate) =>
      candidate.activationId === activationId &&
      candidate.waiting === 'activity',
  );
  if (activation === undefined) {
    throw new Error(
      `A execução ${runId} não tem a atividade ${activationId} em curso.`,
    );
  }
  const { step, stepName } = activation;
  const capture = captureOf({ world, run, step, errorCode });
  if (capture === undefined) {
    throw new Error(
      `Nenhuma borda captura o erro ${errorCode} da etapa ${step}.`,
    );
  }
  const { armed, anyCode } = capture;
  world.record({
    run,
    type: 'run.error-thrown.v1',
    body: {
      runId,
      step,
      stepName,
      errorCode,
      errorName: errorCode,
      origin: 'activity',
    },
    actor: SYSTEM_ACTOR,
  });
  world.record({
    run,
    type: 'run.error-caught.v1',
    body: {
      runId,
      step: armed.step,
      stepName: stepNameOf({
        document: documentOf({ world, run }),
        step: armed.step,
      }),
      exception: armed.exception.id,
      exceptionName: armed.exception.name,
      anyCode,
      errorCode,
    },
    actor: SYSTEM_ACTOR,
  });
  leaveActivation({ world, run, activationId });
}
