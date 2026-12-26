import { fireEvent, render, screen, within } from '@testing-library/react';
import type { OpenBoundaryTimer } from '@/shared/api/process-simulation-boundary-contract';
import type { OpenStep } from '@/shared/api/process-simulation-contract';

import { SimulationStep } from './simulation-step';
import { openStep } from './simulation-test-kit';

const WARN: OpenBoundaryTimer = {
  id: 'b1',
  name: 'Avisar o gerente',
  interrupting: false,
  timeDate: null,
  timeDuration: null,
  timeCycle: 'R3/P1D',
  occurrence: 2,
};
const EXPIRE: OpenBoundaryTimer = {
  ...WARN,
  id: 'b2',
  name: 'Desistir',
  interrupting: true,
  timeDuration: 'P5D',
  timeCycle: null,
  occurrence: null,
};

function renderStep(overrides: Partial<OpenStep>, busy = false) {
  const onAct = vi.fn();
  render(
    <ul>
      <SimulationStep open={openStep(overrides)} busy={busy} onAct={onAct} />
    </ul>,
  );
  return onAct;
}

const timers = () =>
  screen.getByRole('list', { name: 'Tempos dos eventos de borda' });

describe('SimulationStep: tempo do evento de borda', () => {
  it('diz quando cada tempo vence e o que ele faz com a atividade', () => {
    renderStep({ boundaryTimers: [WARN, EXPIRE] });

    const items = within(timers()).getAllByRole('listitem');
    expect(items[0]?.textContent).toContain(
      'Avisar o gerente: vence a cada 1 dia, 3 vezes, ocorrência 2; a atividade continua.',
    );
    expect(items[1]?.textContent).toContain(
      'Desistir: vence após 5 dias; interrompe a atividade.',
    );
  });

  it('vence só o tempo escolhido, separado do prazo da etapa', () => {
    const onAct = renderStep({
      boundaryTimers: [WARN, EXPIRE],
      times: {
        dueIn: { amount: 1, unit: 'days' },
        deadline: null,
        duration: null,
        until: null,
      },
    });

    fireEvent.click(
      screen.getByRole('button', { name: 'Vencer o tempo: Desistir' }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Prazo vencido' }));

    expect(onAct.mock.calls).toEqual([
      [{ type: 'deadline', step: 'a', token: 't1', exception: 'b2' }],
      [{ type: 'deadline', step: 'a', token: 't1' }],
    ]);
  });

  it('espera o pedido em curso', () => {
    renderStep({ boundaryTimers: [WARN] }, true);

    const button = screen.getByRole('button', {
      name: 'Vencer o tempo: Avisar o gerente',
    }) as HTMLButtonElement;
    expect(button.disabled).toBe(true);
  });

  it('não aparece na etapa sem evento de borda de tempo', () => {
    renderStep({});

    expect(
      screen.queryByRole('list', { name: 'Tempos dos eventos de borda' }),
    ).toBeNull();
  });

  it('no subprocesso aberto por dentro, oferece só os eventos de borda', () => {
    renderStep({
      kind: 'subprocess',
      state: 'scope',
      waiting: null,
      resolution: null,
      boundaryTimers: [WARN],
      exceptions: [
        { id: 'b3', name: 'Falhou', trigger: 'error', interrupting: true },
      ],
    });

    expect(
      screen.getByText(/dispara os eventos de borda do subprocesso/),
    ).toBeTruthy();
    expect(
      screen.getAllByRole('button').map((button) => button.textContent),
    ).toEqual([
      'Acionar evento de borda: Falhou',
      'Vencer o tempo: Avisar o gerente',
    ]);
  });
});
