import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { errorRecords } from './run-error-events';

const records = (type: string, body: Readonly<Record<string, unknown>>) =>
  errorRecords(fakeTimelineEntry({ type, body }));

describe('errorRecords', () => {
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
});
