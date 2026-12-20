import { fakeIncidentActivation, fakeRun } from '@/shared/api/run-api-fake';
import { fakePending } from '@/shared/api/run-api-fake-rules';
import { fakeCompensationActivation } from '@/shared/api/run-compensation-fake';
import type { RunClosing } from '@/shared/api/run-contract';

import { runProcessText, runStatusText } from './run-texts';

const CLOSED_AT = '2026-12-10T10:00:00.000Z';

describe('runStatusText', () => {
  it('diz o ciclo de vida da execução sem pedido pendente', () => {
    expect(runStatusText(fakeRun())).toBe('Em andamento');
    expect(runStatusText(fakeRun({ lifecycle: 'paused' }))).toBe('Pausada');
  });

  it('diz que a pausa foi solicitada enquanto a execução não chega ao ponto seguro', () => {
    const run = fakeRun({ pending: fakePending('pause') });

    expect(run.lifecycle).toBe('active');
    expect(runStatusText(run)).toBe('Pausa solicitada');
  });

  it('diz que a retomada foi solicitada, e não que a execução está pausada', () => {
    const run = fakeRun({
      lifecycle: 'paused',
      pending: fakePending('resume'),
    });

    expect(runStatusText(run)).toBe('Retomada solicitada');
  });

  it('diz que a execução em andamento com uma etapa parada precisa de intervenção', () => {
    const run = fakeRun({ activations: [fakeIncidentActivation()] });

    expect(runStatusText(run)).toBe('Precisa de intervenção');
  });

  it('deixa o pedido de pausa e o ciclo de vida valerem mais que a etapa parada', () => {
    const stopped = [fakeIncidentActivation()];

    expect(
      runStatusText(
        fakeRun({ activations: stopped, pending: fakePending('pause') }),
      ),
    ).toBe('Pausa solicitada');
    expect(
      runStatusText(fakeRun({ activations: stopped, lifecycle: 'paused' })),
    ).toBe('Pausada');
  });

  it('diz que a execução cancelada desfaz etapas enquanto há compensação em curso', () => {
    const run = fakeRun({
      lifecycle: 'cancelling',
      pending: fakePending('cancel'),
      activations: [fakeCompensationActivation()],
    });

    expect(runStatusText(run)).toBe('Desfazendo etapas');
  });

  it('a compensação só conta com a execução em cancelamento', () => {
    expect(
      runStatusText(fakeRun({ activations: [fakeCompensationActivation()] })),
    ).toBe('Em andamento');
  });

  it('o cancelamento pedido segue dito como em cancelamento', () => {
    const run = fakeRun({
      lifecycle: 'cancelling',
      pending: fakePending('cancel'),
    });

    expect(runStatusText(run)).toBe('Em cancelamento');
  });

  it('encerrada por migração, diz que foi migrada e não que foi concluída', () => {
    const migrated = fakeRun({
      lifecycle: 'closed',
      activations: [],
      closing: {
        cause: 'migrated',
        outcome: null,
        reason: null,
        closedAt: CLOSED_AT,
      },
    });

    expect(runStatusText(migrated)).toBe('Migrada para outra execução');
  });

  it('encerrada, diz como acabou', () => {
    const closed = (closing: RunClosing) =>
      fakeRun({ lifecycle: 'closed', activations: [], closing });

    expect(
      runStatusText(
        closed({
          cause: 'failed',
          outcome: null,
          reason: null,
          closedAt: CLOSED_AT,
        }),
      ),
    ).toBe('Falhou');
    expect(
      runStatusText(
        closed({
          cause: 'cancelled',
          outcome: null,
          reason: null,
          closedAt: CLOSED_AT,
        }),
      ),
    ).toBe('Cancelada');
    expect(
      runStatusText(
        closed({
          cause: 'completed',
          outcome: { kind: 'completed', label: 'Aprovado' },
          reason: null,
          closedAt: CLOSED_AT,
        }),
      ),
    ).toBe('Concluída: Aprovado');
    expect(
      runStatusText(
        closed({
          cause: 'completed',
          outcome: null,
          reason: null,
          closedAt: CLOSED_AT,
        }),
      ),
    ).toBe('Concluída');
  });

  it('encerrada, o pedido que sobrou não muda o desfecho', () => {
    const run = fakeRun({
      lifecycle: 'closed',
      activations: [],
      pending: fakePending('pause'),
      closing: {
        cause: 'cancelled',
        outcome: null,
        reason: null,
        closedAt: CLOSED_AT,
      },
    });

    expect(runStatusText(run)).toBe('Cancelada');
  });
});

describe('runProcessText', () => {
  it('diz o processo e a versão em que a execução roda', () => {
    expect(runProcessText(fakeRun())).toBe('Compras, versão 1');
    expect(runProcessText(fakeRun({ processName: null }))).toBe(
      'Processo, versão 1',
    );
  });
});
