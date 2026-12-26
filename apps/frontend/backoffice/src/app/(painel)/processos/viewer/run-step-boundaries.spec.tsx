import { render, screen, within } from '@testing-library/react';

import type { RunBoundary } from '@/shared/api/run-boundaries-contract';
import { formatMoment } from '@/shared/process/process-moment';

import { RunStepBoundaries } from './run-step-boundaries';

const DUE_AT = '2026-12-12T09:00:00.000Z';
const TIMER: RunBoundary = {
  step: 'review',
  id: 'late',
  name: 'Passou de dois dias',
  trigger: 'timer',
  interrupting: false,
  dueAt: DUE_AT,
};

function boundaryText(extra: Partial<RunBoundary> = {}) {
  render(<RunStepBoundaries boundaries={[{ ...TIMER, ...extra }]} />);
  const section = screen.getByRole('region', {
    name: 'Eventos de borda ativos',
  });
  return within(section).getByRole('listitem').textContent;
}

describe('RunStepBoundaries', () => {
  it('não mostra nada na etapa sem evento de borda armado', () => {
    const { container } = render(<RunStepBoundaries boundaries={[]} />);

    expect(container.firstChild).toBeNull();
  });

  it('diz o nome, o gatilho, o que o disparo faz e quando o tempo vence', () => {
    expect(boundaryText()).toBe(
      `Passou de dois diasDispara pelo tempo; a atividade continua.Vence em ${formatMoment(DUE_AT)}`,
    );
  });

  it.each<[string, Partial<RunBoundary>, string]>([
    [
      'com fim',
      { occurrence: 2, occurrences: 5 },
      '(ocorrência 2 de 5, faltam 3 depois desta)',
    ],
    ['sem fim', { occurrence: 2 }, '(ocorrência 2)'],
  ])('diz a ocorrência da repetição %s', (_case, extra, text) => {
    expect(boundaryText(extra)).toContain(text);
  });

  it('não mostra vencimento no evento que não é de tempo', () => {
    const text = boundaryText({
      trigger: 'message',
      interrupting: true,
      dueAt: undefined,
    });

    expect(text).toBe(
      'Passou de dois diasDispara por uma mensagem; interrompe a atividade.',
    );
  });

  it('mostra o evento sem nome e o de gatilho que o painel não conhece', () => {
    const text = boundaryText({
      name: '',
      trigger: undefined,
      dueAt: undefined,
    });

    expect(text).toBe(
      'Evento de borda sem nomeSe disparar, a atividade continua.',
    );
  });
});
