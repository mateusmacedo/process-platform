import { fakeRun } from './run-api-fake';
import type { RunActivation, RunData } from './run-contract';

/** A etapa que espera a execução filha `run-2`: sem tarefa, com o que o teste não informar. */
export function fakeChildActivation(
  overrides: Partial<RunActivation> = {},
): RunActivation {
  return {
    activationId: 'token-4',
    taskId: null,
    step: 'sub-1',
    stepName: 'Cobrança',
    waiting: 'child',
    milestone: null,
    childRunId: 'run-2',
    ...overrides,
  };
}

/** Uma execução filha ativa da execução `run-1`, com o que o teste não informar. */
export function fakeChildRun(overrides: Partial<RunData> = {}): RunData {
  return fakeRun({
    runId: 'run-2',
    processId: 'p-2',
    processName: 'Cobrança',
    parentRunId: 'run-1',
    parentActivationId: 'token-4',
    activations: [],
    ...overrides,
  });
}
