import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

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
