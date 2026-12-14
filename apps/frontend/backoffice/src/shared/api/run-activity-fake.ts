import type { RunActivation } from './run-contract';
import type { IncidentData } from './run-incident-contract';
import { fakeIncident } from './run-incident-fake';

export const FAKE_ACTIVITY_TITLE = 'Requisição HTTP';

/** A etapa que executa uma atividade automática: sem tarefa, com o título `FAKE_ACTIVITY_TITLE` e o que o teste não informar. */
export function fakeActivityActivation(
  overrides: Partial<RunActivation> = {},
): RunActivation {
  return {
    activationId: 'token-5',
    taskId: null,
    step: 'activity-1',
    stepName: 'Avisar o fornecedor',
    waiting: 'activity',
    milestone: null,
    activityTitle: FAKE_ACTIVITY_TITLE,
    ...overrides,
  };
}

/** O incidente da atividade que falhou sem repetição: repetir, pular ou confirmar, com o motivo `secret_missing`. */
export function fakeActivityFailedIncident(
  overrides: Partial<IncidentData> = {},
): IncidentData {
  return fakeIncident({
    stepName: 'Avisar o fornecedor',
    cause: 'activity-failed',
    detail: { code: 'secret_missing' },
    allowedResolutions: ['retry', 'skip', 'confirm'],
    ...overrides,
  });
}

/** O incidente do efeito incerto: confirmar com os valores do resultado ou repetir. */
export function fakeUncertainEffectIncident(
  overrides: Partial<IncidentData> = {},
): IncidentData {
  return fakeIncident({
    stepName: 'Avisar o fornecedor',
    cause: 'uncertain-effect',
    allowedResolutions: ['confirm', 'retry'],
    fields: [{ id: 'status', label: 'Status', type: 'number', required: true }],
    ...overrides,
  });
}
