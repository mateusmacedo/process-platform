import { openIncident } from './incidents';
import type { ActivationRecord, IncidentRecord } from './records';
import type { ExecutionWorld } from './world';

/** O erro que um Fim de erro lança sem borda que o capture. */
export interface UncaughtError {
  readonly runId: string;
  /** A ativação cujo caminho chega ao Fim de erro. */
  readonly activationId: string;
  readonly step: string;
  readonly stepName: string;
  readonly errorName: string;
  readonly errorCode: string;
}

export interface UncaughtErrorParams extends UncaughtError {
  readonly world: ExecutionWorld;
}

/** O ciclo sem Laço que passou do máximo de voltas. */
export interface StoppedCycle {
  readonly runId: string;
  /** A ativação cujo caminho volta à Convergência. */
  readonly activationId: string;
  /** A Convergência em que a volta entra. */
  readonly step: string;
  readonly stepName: string;
}

export interface StoppedCycleParams extends StoppedCycle {
  readonly world: ExecutionWorld;
}

/** O máximo de voltas do ciclo sem Laço, como o `LoopPasses.MAX` do interpretador. */
const CYCLE_LIMIT = 100;

/** A ativação do caminho que para, na etapa em que ele parou. */
function stoppedAt({
  world,
  runId,
  activationId,
  step,
  stepName,
}: StoppedCycleParams): ActivationRecord {
  const activation = world
    .run(runId)
    .activations.find((candidate) => candidate.activationId === activationId);
  if (activation === undefined) {
    throw new Error(`A execução ${runId} não tem a ativação ${activationId}.`);
  }
  return { ...activation, step, stepName };
}

/** O incidente `cycle-limit` na ficha parada na Convergência; não tem formulário, e só aceita repetir. */
export function stopCycle(params: StoppedCycleParams): IncidentRecord {
  const { world, runId, stepName } = params;
  return openIncident({
    world,
    run: world.run(runId),
    activation: stoppedAt(params),
    cause: 'cycle-limit',
    detail: {
      code: null,
      message: `O ciclo passou ${CYCLE_LIMIT} vezes por "${stepName}" sem seguir adiante.`,
    },
  });
}

/**
 * `run.error-thrown.v1` e o incidente `unhandled-error` na ficha parada onde o erro saiu, como o interpretador os
 * grava; o incidente não tem formulário.
 */
export function throwUncaughtError(
  params: UncaughtErrorParams,
): IncidentRecord {
  const { world, runId, step, stepName, errorName, errorCode } = params;
  const run = world.run(runId);
  const activation = stoppedAt(params);
  world.record({
    run,
    type: 'run.error-thrown.v1',
    body: {
      runId,
      step,
      stepName,
      errorCode,
      errorName,
      origin: 'event',
    },
  });
  return openIncident({
    world,
    run,
    activation,
    cause: 'unhandled-error',
    detail: {
      code: errorCode,
      message: `O erro "${errorName}" não foi capturado.`,
    },
  });
}
