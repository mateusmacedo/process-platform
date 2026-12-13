import type { RunActivation } from './run-contract';

/**
 * A tarefa de compensação em curso, que desfaz a etapa `step-1` concluída: uma pessoa a decide, com o que o teste não
 * informar.
 */
export function fakeCompensationActivation(
  overrides: Partial<RunActivation> = {},
): RunActivation {
  return {
    activationId: 'token-6',
    taskId: 'run-1.a-1',
    step: 'step-1',
    stepName: 'Desfazer: Revisar contrato',
    waiting: 'person',
    milestone: null,
    compensationOf: 'step-1',
    ...overrides,
  };
}
