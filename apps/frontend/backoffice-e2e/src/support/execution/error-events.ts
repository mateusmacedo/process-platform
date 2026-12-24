import { openIncident } from './incidents';
import type { IncidentRecord } from './records';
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

/**
 * `run.error-thrown.v1` e o incidente `unhandled-error` na ficha parada onde o erro saiu, como o interpretador os
 * grava; o incidente não tem formulário.
 */
export function throwUncaughtError(
  params: UncaughtErrorParams,
): IncidentRecord {
  const { world, runId, activationId, step, stepName } = params;
  const { errorName, errorCode } = params;
  const run = world.run(runId);
  const activation = run.activations.find(
    (candidate) => candidate.activationId === activationId,
  );
  if (activation === undefined) {
    throw new Error(`A execução ${runId} não tem a ativação ${activationId}.`);
  }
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
    activation: { ...activation, step, stepName },
    cause: 'unhandled-error',
    detail: {
      code: errorCode,
      message: `O erro "${errorName}" não foi capturado.`,
    },
  });
}
