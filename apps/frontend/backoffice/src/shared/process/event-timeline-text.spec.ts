import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { timelineText } from './timeline-text';

const BODY = {
  step: 'a',
  stepName: 'Cobrar',
  escalationName: 'Atraso',
  escalationCode: 'AT',
  signalName: 'pago',
  exceptionName: 'Borda',
  origin: 'child',
};

describe('linha do tempo: escalações e sinais', () => {
  it.each([
    [
      'run.escalation-thrown.v1',
      'Escalação "Atraso" (código AT) lançada na etapa "Cobrar" pelo processo chamado',
    ],
    [
      'run.escalation-caught.v1',
      'Escalação de código AT capturada pela borda "Borda" na etapa "Cobrar"',
    ],
    [
      'run.escalation-unresolved.v1',
      'Escalação "Atraso" (código AT) sem captura na etapa "Cobrar": o caminho seguiu',
    ],
    [
      'run.escalation-propagated.v1',
      'Escalação "Atraso" (código AT) sem captura aqui: sobe para o processo que chamou esta execução',
    ],
    ['run.signal-thrown.v1', 'Sinal "pago" lançado na etapa "Cobrar"'],
    [
      'run.signal-caught.v1',
      'Sinal "pago" capturado pela borda "Borda" na etapa "Cobrar"',
    ],
  ])('diz o fato %s', (type, text) => {
    expect(timelineText(fakeTimelineEntry({ type, body: BODY }))).toBe(text);
  });

  it('diz que a borda sem código aceita qualquer escalação', () => {
    const caught = fakeTimelineEntry({
      type: 'run.escalation-caught.v1',
      body: { ...BODY, anyCode: true, interrupting: true },
    });

    expect(timelineText(caught)).toBe(
      'Escalação de código AT capturada pela borda "Borda", que aceita qualquer escalação, na etapa "Cobrar", interrompendo a atividade',
    );
  });

  it('diz o fato sem nome nem origem', () => {
    const entry = (type: string) =>
      timelineText(fakeTimelineEntry({ type, body: { interrupting: false } }));

    expect(entry('run.escalation-thrown.v1')).toBe(
      'Escalação lançada na etapa "sem nome"',
    );
    expect(entry('run.signal-caught.v1')).toBe(
      'Sinal capturado pela borda "sem nome" na etapa "sem nome", sem interromper a atividade',
    );
  });
});
