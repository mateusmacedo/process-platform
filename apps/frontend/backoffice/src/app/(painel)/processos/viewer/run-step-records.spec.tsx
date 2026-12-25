import { render, screen } from '@testing-library/react';

import { RunStepRecords } from './run-step-records';

describe('RunStepRecords: erros do processo', () => {
  it('diz o erro lançado e o capturado na etapa', () => {
    const at = '2026-12-24T12:00:00Z';
    render(
      <RunStepRecords
        details={{
          stepRef: 'task-1',
          name: 'Conferir',
          entries: [],
          events: [
            { at, kind: 'error-thrown', label: 'Conferir', detail: 'PED_1' },
            { at, kind: 'error-caught', label: 'Conferir' },
          ],
        }}
      />,
    );

    expect(screen.getByText('Erro lançado: PED_1')).toBeDefined();
    expect(screen.getByText('Erro capturado')).toBeDefined();
  });
});

describe('RunStepRecords: escalação, sinal e mensagem', () => {
  it.each([
    ['escalation-thrown', 'Escalação lançada'],
    ['escalation-caught', 'Escalação capturada'],
    ['escalation-unresolved', 'Escalação sem captura'],
    ['signal-thrown', 'Sinal lançado'],
    ['signal-caught', 'Sinal capturado'],
    ['message-sent', 'Mensagem enviada'],
    ['message-caught', 'Mensagem capturada'],
    [
      'activity-cancelled',
      'Atividade cancelada, e o efeito dela pode ter ocorrido',
    ],
  ] as const)('diz o registro %s', (kind, text) => {
    render(
      <RunStepRecords
        details={{
          stepRef: 'etapa',
          name: 'Etapa',
          entries: [],
          events: [{ at: '', kind, label: 'Etapa', detail: 'pago' }],
        }}
      />,
    );

    expect(screen.getByText(`${text}: pago`)).toBeDefined();
  });
});
