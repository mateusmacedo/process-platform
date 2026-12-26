import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

import {
  scopeTerminatedText,
  terminatedScopeDetail,
  terminationCause,
} from './termination-timeline-text';
import { timelineText } from './timeline-text';

const TERMINATION = { step: 'fim', name: 'Pedido recusado' };

/** O fato do término do subprocesso Conferência, com duas etapas, um item e uma atividade em curso. */
const ON_SUBPROCESS = {
  runId: 'run-1',
  level: 'subprocess',
  scope: 'conferencia',
  scopeName: 'Conferência',
  step: 'conferencia/fim',
  stepName: 'Encerrar conferência',
  cancelledSteps: 2,
  cancelledItems: 1,
  cancelledActivities: 1,
  droppedArrivals: 0,
};

const entryOf = (body: Readonly<Record<string, unknown>>) =>
  fakeTimelineEntry({ type: 'run.scope-terminated.v1', body });

describe('término na linha do tempo', () => {
  it('diz o subprocesso encerrado, o que saiu e o efeito possível', () => {
    expect(timelineText(entryOf(ON_SUBPROCESS))).toBe(
      'Encerrar conferência: término, encerrou tudo no subprocesso Conferência. 2 etapas abertas foram encerradas. 1 item do "para cada" foi cancelado. 1 atividade automática em curso foi cancelada, e o efeito dela pode ter ocorrido.',
    );
  });

  it('na raiz, diz que encerrou o processo', () => {
    expect(
      scopeTerminatedText(
        entryOf({
          level: 'process',
          step: 'fim',
          stepName: 'Pedido recusado',
          cancelledSteps: 0,
          cancelledItems: 0,
          cancelledActivities: 0,
          droppedArrivals: 1,
        }),
      ),
    ).toBe(
      'Pedido recusado: término, encerrou tudo no processo. 1 caminho que estava a caminho da próxima etapa não seguiu.',
    );
  });

  it('sem os nomes, usa o endereço; sem nada, diz só o Fim', () => {
    expect(
      scopeTerminatedText(entryOf({ scope: 'sub', step: 'sub/fim' })),
    ).toContain('sub/fim: término, encerrou tudo no subprocesso sub.');
    expect(scopeTerminatedText(entryOf({}))).toBe(
      'Fim: término, encerrou tudo no processo. Nada mais estava aberto.',
    );
    expect(terminatedScopeDetail(entryOf({}))).toBe('Nada mais estava aberto.');
  });

  it('diz o encerramento por término com o desfecho do Fim', () => {
    const closed = (body: Readonly<Record<string, unknown>>) =>
      timelineText(
        fakeTimelineEntry({
          type: 'run.closed.v1',
          body: { cause: 'completed', termination: TERMINATION, ...body },
        }),
      );

    expect(closed({ outcome: { label: 'Recusado' } })).toBe(
      'Processo encerrado pelo Fim com término "Pedido recusado": Recusado',
    );
    expect(closed({})).toBe(
      'Processo encerrado pelo Fim com término "Pedido recusado"',
    );
  });

  it('diz que o término cancelou a atividade automática e que o efeito pode ter ocorrido', () => {
    expect(
      timelineText(
        fakeTimelineEntry({
          type: 'run.activity-cancelled.v1',
          body: {
            step: 'cobrar',
            stepName: 'Cobrar cliente',
            activityTitle: 'Requisição HTTP',
            termination: TERMINATION,
          },
        }),
      ),
    ).toBe(
      'Atividade "Requisição HTTP" da etapa "Cobrar cliente" cancelada pelo Fim com término "Pedido recusado": o efeito dela pode ter ocorrido',
    );
  });

  it.each([
    [
      'task.withdrawn.v1',
      'Etapa encerrada: um Fim com término encerrou o que ainda estava aberto',
    ],
    [
      'run.timer-withdrawn.v1',
      'Temporizador retirado: um Fim com término encerrou o que ainda estava aberto',
    ],
    [
      'run.signal-wait-withdrawn.v1',
      'Espera do sinal retirada: um Fim com término encerrou o que ainda estava aberto',
    ],
    [
      'run.child-withdrawn.v1',
      'Espera da execução filha retirada: um Fim com término encerrou o que ainda estava aberto',
    ],
    [
      'run.activity-withdrawn.v1',
      'Atividade retirada: um Fim com término encerrou o que ainda estava aberto',
    ],
    [
      'run.incident-withdrawn.v1',
      'Intervenção retirada: um Fim com término encerrou o que ainda estava aberto',
    ],
  ])('diz que o término retirou a espera: %s', (type, text) => {
    expect(
      timelineText(fakeTimelineEntry({ type, body: { reason: 'terminated' } })),
    ).toBe(text);
  });

  it('diz a retirada da espera de uma mensagem pelo término', () => {
    expect(
      timelineText(
        fakeTimelineEntry({
          type: 'run.message-wait-withdrawn.v1',
          body: { reason: 'terminated' },
        }),
      ),
    ).toContain('um Fim com término encerrou o que ainda estava aberto');
  });
});

describe('terminationCause', () => {
  it('diz o Fim pelo nome, pelo endereço ou só o término', () => {
    expect(terminationCause(entryOf({ termination: TERMINATION }))).toBe(
      'pelo Fim com término "Pedido recusado"',
    );
    expect(terminationCause(entryOf({ termination: { step: 'fim' } }))).toBe(
      'pelo Fim com término "fim"',
    );
    expect(terminationCause(entryOf({ termination: {} }))).toBe(
      'por um Fim com término',
    );
  });

  it('no fato sem término, não diz nada', () => {
    expect(terminationCause(entryOf({}))).toBeNull();
    expect(terminationCause(entryOf({ termination: null }))).toBeNull();
  });

  it.each(['Concluído', 'Caminho sem continuação'])(
    'sem um Fim, encerra com o desfecho que o serviço deu: %s',
    (label) => {
      const closed = fakeTimelineEntry({
        type: 'run.closed.v1',
        body: { cause: 'completed', outcome: { kind: 'completed', label } },
      });

      expect(timelineText(closed)).toBe(`Processo concluído: ${label}`);
    },
  );
});
