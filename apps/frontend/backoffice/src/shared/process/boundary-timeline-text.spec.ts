import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { formatMoment } from './process-moment';
import { timelineText } from './timeline-text';

const DUE_AT = '2026-12-12T09:00:00.000Z';
const FIRED_LATER = '2026-12-13T10:30:00.000Z';

const TRIGGERED = {
  step: 'a',
  stepName: 'Analisar',
  exception: 'late',
  exceptionName: 'Passou de dois dias',
  trigger: 'timer',
  interrupting: false,
  dueAt: DUE_AT,
  firedAt: DUE_AT,
  cancelledItems: 0,
};

const CANCELLED = {
  step: 'a',
  stepName: 'Cobrar',
  activityTitle: 'Chamada HTTP',
  exception: 'stop',
  exceptionName: 'Cliente cancelou',
};

const textOf = (type: string, body: Readonly<Record<string, unknown>>) =>
  timelineText(fakeTimelineEntry({ type, body }));

describe('linha do tempo: eventos de borda', () => {
  it.each<[string, Readonly<Record<string, unknown>>, string]>([
    [
      'sem interromper',
      {},
      `Borda "Passou de dois dias" disparada pelo tempo na etapa "Analisar", sem interromper a atividade (previsto para ${formatMoment(DUE_AT)})`,
    ],
    [
      'que interrompe e cancela itens',
      { interrupting: true, cancelledItems: 2 },
      `Borda "Passou de dois dias" disparada pelo tempo na etapa "Analisar", interrompendo a atividade (previsto para ${formatMoment(DUE_AT)}). 2 itens do "para cada" foram cancelados.`,
    ],
    [
      'com atraso',
      { firedAt: FIRED_LATER },
      `Borda "Passou de dois dias" disparada pelo tempo na etapa "Analisar", sem interromper a atividade (previsto para ${formatMoment(DUE_AT)}, disparou em ${formatMoment(FIRED_LATER)})`,
    ],
    [
      'que se repete',
      { occurrence: 3 },
      `Borda "Passou de dois dias" disparada pelo tempo na etapa "Analisar", sem interromper a atividade (previsto para ${formatMoment(DUE_AT)}, ocorrência 3)`,
    ],
  ])('diz o disparo %s', (_case, extra, text) => {
    expect(
      textOf('run.boundary-triggered.v1', { ...TRIGGERED, ...extra }),
    ).toBe(text);
  });

  it('diz o disparo sem os dados que o serviço não mandou', () => {
    expect(textOf('run.boundary-triggered.v1', { trigger: 'outro' })).toBe(
      'Borda "sem nome" disparada na etapa "sem nome"',
    );
  });

  it.each([
    ['timer', 'pelo tempo'],
    ['signal', 'por um sinal'],
    ['person', 'por uma pessoa'],
    ['outro', 'pelo processo'],
  ])('diz o que cancelou a atividade automática: %s', (trigger, cause) => {
    expect(textOf('run.activity-cancelled.v1', { ...CANCELLED, trigger })).toBe(
      `Atividade "Chamada HTTP" da etapa "Cobrar" cancelada ${cause}, na borda "Cliente cancelou": o efeito dela pode ter ocorrido`,
    );
  });

  it('diz a mensagem que cancelou a atividade automática', () => {
    const body = {
      ...CANCELLED,
      trigger: 'message',
      messageName: 'pedido.cancelado',
    };

    expect(textOf('run.activity-cancelled.v1', body)).toBe(
      'Atividade "Chamada HTTP" da etapa "Cobrar" cancelada pela mensagem "pedido.cancelado", na borda "Cliente cancelou": o efeito dela pode ter ocorrido',
    );
  });

  it('lê o cancelamento antigo, sem a borda nem o gatilho, como o de uma mensagem', () => {
    expect(textOf('run.activity-cancelled.v1', {})).toBe(
      'Atividade da etapa "sem nome" cancelada por uma mensagem: o efeito dela pode ter ocorrido',
    );
  });
});
