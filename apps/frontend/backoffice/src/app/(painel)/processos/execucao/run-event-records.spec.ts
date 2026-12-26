import { fakeTimelineEntry } from '@/shared/api/run-api-fake';
import { formatMoment } from '@/shared/process/process-moment';

import { eventRecords } from './run-event-records';

const records = (type: string, body: Readonly<Record<string, unknown>>) =>
  eventRecords(fakeTimelineEntry({ type, body }));

describe('eventRecords', () => {
  it('põe o erro lançado na etapa, com o nome e o código', () => {
    const [record] = records('run.error-thrown.v1', {
      step: 'fim',
      stepName: 'Falhou',
      errorName: 'Recusado',
      errorCode: 'REC',
    });

    expect(record).toMatchObject({
      stepRef: 'fim',
      name: 'Falhou',
      event: { kind: 'error-thrown', detail: 'Recusado (código REC)' },
    });
  });

  it('põe o erro capturado na etapa e na borda do mesmo subprocesso', () => {
    const [onStep, onBoundary] = records('run.error-caught.v1', {
      step: 'sub/a',
      exception: 'borda',
      exceptionName: 'Recusa',
      errorCode: 'REC',
    });

    expect(onStep).toMatchObject({
      stepRef: 'sub/a',
      name: 'sub/a',
      event: { detail: 'código REC' },
    });
    expect(onBoundary).toMatchObject({
      stepRef: 'sub/borda',
      name: 'Recusa',
      event: { kind: 'error-caught', stepRef: 'sub/borda' },
    });
  });

  it('dá só a etapa sem a borda e o endereço dela sem o nome', () => {
    expect(records('run.error-caught.v1', { step: 'a' })).toHaveLength(1);
    const [, boundary] = records('run.error-caught.v1', {
      step: 'a',
      exception: 'b',
    });

    expect(boundary.name).toBe('b');
    expect(boundary.event.detail).toBeUndefined();
  });

  it('não registra outro fato nem o fato sem etapa', () => {
    expect(records('run.step-decided.v1', { step: 'a' })).toEqual([]);
    expect(records('run.error-thrown.v1', {})).toEqual([]);
  });

  it.each([
    ['run.escalation-thrown.v1', 'escalation-thrown', 'Atraso (código AT)'],
    [
      'run.escalation-unresolved.v1',
      'escalation-unresolved',
      'Atraso (código AT)',
    ],
    ['run.signal-thrown.v1', 'signal-thrown', 'pedido-pago'],
    ['run.message-sent.v1', 'message-sent', 'pedido.recebido'],
    ['run.activity-cancelled.v1', 'activity-cancelled', 'Chamada HTTP'],
  ])('deixa o lançamento na etapa (%s)', (type, kind, detail) => {
    const body = {
      step: 'fim',
      stepName: 'Fim',
      escalationName: 'Atraso',
      escalationCode: 'AT',
      signalName: 'pedido-pago',
      messageName: 'pedido.recebido',
      activityTitle: 'Chamada HTTP',
    };

    const found = records(type, body);

    expect(found.map((record) => record.event.kind)).toEqual([kind]);
    expect(found[0].event.detail).toBe(detail);
  });

  it.each([
    ['run.escalation-caught.v1', 'escalation-caught', 'código AT'],
    ['run.signal-caught.v1', 'signal-caught', 'pedido-pago'],
    ['run.message-caught.v1', 'message-caught', 'pedido.recebido'],
  ])('leva a captura à etapa e à borda (%s)', (type, kind, detail) => {
    const body = {
      step: 'sub/tarefa',
      exception: 'borda',
      escalationCode: 'AT',
      signalName: 'pedido-pago',
      messageName: 'pedido.recebido',
    };

    const found = records(type, body);

    expect(found.map((record) => record.stepRef)).toEqual([
      'sub/tarefa',
      'sub/borda',
    ]);
    expect(found[1].event).toMatchObject({ kind, detail });
  });
});

describe('eventRecords: disparo do evento de borda', () => {
  const DUE_AT = '2026-12-12T09:00:00.000Z';
  const TRIGGERED = {
    step: 'sub/tarefa',
    stepName: 'Analisar',
    exception: 'late',
    exceptionName: 'Passou de dois dias',
    trigger: 'timer',
    interrupting: true,
    dueAt: DUE_AT,
    firedAt: DUE_AT,
    cancelledItems: 2,
    occurrence: 3,
  };

  it('leva o disparo à etapa e à borda, com o gatilho, o previsto, a ocorrência e os itens cancelados', () => {
    const found = records('run.boundary-triggered.v1', TRIGGERED);

    expect(found.map(({ stepRef, name }) => [stepRef, name])).toEqual([
      ['sub/tarefa', 'Analisar'],
      ['sub/late', 'Passou de dois dias'],
    ]);
    expect(found[1].event).toMatchObject({
      kind: 'boundary-triggered',
      detail: 'Passou de dois dias',
      note: `Disparou pelo tempo, previsto para ${formatMoment(DUE_AT)}, ocorrência 3. 2 itens do "para cada" foram cancelados.`,
    });
  });

  it('não inventa observação no disparo sem gatilho nem números', () => {
    const [onStep] = records('run.boundary-triggered.v1', { step: 'a' });

    expect(onStep.event.note).toBeUndefined();
    expect(onStep.event.detail).toBeUndefined();
  });

  it('não põe observação nos outros fatos', () => {
    const [onStep] = records('run.signal-caught.v1', { step: 'a' });

    expect(onStep.event.note).toBeUndefined();
  });
});

describe('eventRecords: término', () => {
  it('põe no Fim o que o término encerrou', () => {
    const [record] = records('run.scope-terminated.v1', {
      step: 'sub/fim',
      stepName: 'Encerrar',
      scope: 'sub',
      scopeName: 'Conferência',
      cancelledSteps: 2,
    });

    expect(record).toMatchObject({
      stepRef: 'sub/fim',
      name: 'Encerrar',
      event: {
        kind: 'terminated',
        detail: '2 etapas abertas foram encerradas.',
      },
    });
  });

  it('diz na atividade cancelada qual Fim a cancelou', () => {
    const cancelled = {
      step: 'cobrar',
      stepName: 'Cobrar',
      activityTitle: 'Requisição HTTP',
    };
    const [byEnd] = records('run.activity-cancelled.v1', {
      ...cancelled,
      termination: { step: 'fim', name: 'Recusado' },
    });
    const [byBoundary] = records('run.activity-cancelled.v1', cancelled);

    expect(byEnd.event).toMatchObject({
      kind: 'activity-cancelled',
      detail: 'Requisição HTTP',
      note: 'Cancelada pelo Fim com término "Recusado".',
    });
    expect(byBoundary.event.note).toBeUndefined();
  });
});
