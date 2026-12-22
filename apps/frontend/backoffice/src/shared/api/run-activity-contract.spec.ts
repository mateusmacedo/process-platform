import { toRun } from './run-contract-readers';
import { toIncident } from './run-incident-contract';

const RUN_BODY = {
  runId: 'run-1',
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-1',
  processVersion: 2,
  processName: 'Compras',
  bindingKey: 'compras',
  bindingVersion: 1,
  milestones: [],
  trigger: 'manual',
  startedBy: 'person-1',
  startedAt: '2026-12-10T09:00:00Z',
  lifecycle: 'active',
  pending: null,
  closing: null,
};

const ACTIVITY_ACTIVATION = {
  activationId: 'token-5',
  taskId: null,
  step: 'activity-1',
  stepName: 'Avisar o fornecedor',
  waiting: 'activity',
  milestone: null,
  activityTitle: 'Requisição HTTP',
};

const INCIDENT_BODY = {
  incidentId: 'inc-1',
  runId: 'run-1',
  activationId: 'token-5',
  step: 'activity-1',
  stepName: 'Avisar o fornecedor',
  state: 'open',
  openedAt: '2026-12-12T08:00:00Z',
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-1',
  processVersion: 2,
};

describe('toRun, etapa de atividade', () => {
  it('aceita a espera de atividade com o título', () => {
    const run = toRun({ ...RUN_BODY, activations: [ACTIVITY_ACTIVATION] });

    expect(run?.activations).toEqual([
      expect.objectContaining({
        step: 'activity-1',
        waiting: 'activity',
        activityTitle: 'Requisição HTTP',
      }),
    ]);
  });

  it('aceita a espera de atividade sem título', () => {
    const { activityTitle: _title, ...untitled } = ACTIVITY_ACTIVATION;

    const run = toRun({ ...RUN_BODY, activations: [untitled] });

    expect(run?.activations).toHaveLength(1);
    expect(run?.activations[0]?.activityTitle).toBeUndefined();
  });

  it('ainda recusa a espera que o painel não conhece', () => {
    const run = toRun({
      ...RUN_BODY,
      activations: [{ ...ACTIVITY_ACTIVATION, waiting: 'novo' }],
    });

    expect(run).toBeNull();
  });
});

describe('toIncident, atividade', () => {
  it.each(['activity-failed', 'uncertain-effect'] as const)(
    'aceita a origem %s com as resoluções do serviço',
    (cause) => {
      const incident = toIncident({
        ...INCIDENT_BODY,
        cause,
        allowedResolutions: ['confirm', 'retry', 'skip', 'novo'],
      });

      expect(incident?.cause).toBe(cause);
      expect(incident?.allowedResolutions).toEqual([
        'confirm',
        'retry',
        'skip',
      ]);
    },
  );

  it('lê o motivo da falha com o código e a mensagem', () => {
    const incident = toIncident({
      ...INCIDENT_BODY,
      cause: 'activity-failed',
      detail: { code: 'secret_missing', message: 'Sem segredo.' },
    });

    expect(incident?.detail).toEqual({
      code: 'secret_missing',
      message: 'Sem segredo.',
    });
  });

  it('lê o motivo que traz só o código ou só a mensagem', () => {
    const onlyCode = toIncident({
      ...INCIDENT_BODY,
      cause: 'activity-failed',
      detail: { code: 'invalid_destination' },
    });
    const onlyMessage = toIncident({
      ...INCIDENT_BODY,
      cause: 'activity-failed',
      detail: { message: 'Destino recusado.' },
    });

    expect(onlyCode?.detail).toEqual({ code: 'invalid_destination' });
    expect(onlyMessage?.detail).toEqual({ message: 'Destino recusado.' });
  });

  it.each([undefined, null, 'texto', {}, { code: ' ', message: 3 }])(
    'deixa o incidente sem motivo quando o detalhe é %j',
    (detail) => {
      const incident = toIncident({
        ...INCIDENT_BODY,
        cause: 'activity-failed',
        detail,
      });

      expect(incident?.cause).toBe('activity-failed');
      expect(incident?.detail).toBeUndefined();
    },
  );

  it('ainda recusa a origem que o painel não conhece', () => {
    expect(toIncident({ ...INCIDENT_BODY, cause: 'novo' })).toBeNull();
  });
});
