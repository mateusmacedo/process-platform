import { render, screen } from '@testing-library/react';

import type { FlowTimer } from '@/shared/api/process-simulation-flow-contract';

import { FlowTimeNote } from './simulation-flow-time';
import { openStep } from './simulation-test-kit';

const NO_TIMER: FlowTimer = {
  timeDate: null,
  timeDuration: null,
  timeCycle: null,
};

/** As etapas abertas do teste, com os prazos vazios. */
const PLAIN = openStep();

function waitingFor(times: Partial<FlowTimer>) {
  return openStep({
    kind: 'timer',
    waiting: 'time',
    times: { ...PLAIN.times, timer: { ...NO_TIMER, ...times } },
  });
}

describe('FlowTimeNote', () => {
  it.each([
    [{ timeDuration: 'P2D' }, 'Espera 2 dias.'],
    [{ timeCycle: 'R/P1D' }, 'Espera a próxima vez: a cada 1 dia.'],
  ])('diz o tempo que a etapa espera: %j', (times, text) => {
    render(<FlowTimeNote open={waitingFor(times)} />);

    expect(screen.getByText(text)).toBeDefined();
  });

  it('diz a data que a etapa espera', () => {
    render(
      <FlowTimeNote
        open={waitingFor({ timeDate: '2027-01-31T18:00:00-03:00' })}
      />,
    );

    expect(screen.getByText(/^Até .*2027/)).toBeDefined();
  });

  it.each(['timer', 'wait-event'])(
    'avisa que o tempo de "%s" não foi calculado e a etapa ficou com uma pessoa',
    (kind) => {
      render(<FlowTimeNote open={openStep({ kind, waiting: 'person' })} />);

      expect(
        screen.getByText(/^Não deu para calcular o tempo desta espera/),
      ).toBeDefined();
    },
  );

  it('não diz nada da etapa de uma pessoa nem do tempo no formato antigo', () => {
    const { container, rerender } = render(<FlowTimeNote open={PLAIN} />);

    expect(container.textContent).toBe('');
    rerender(
      <FlowTimeNote open={openStep({ kind: 'timer', waiting: 'time' })} />,
    );

    expect(container.textContent).toBe('');
  });
});
