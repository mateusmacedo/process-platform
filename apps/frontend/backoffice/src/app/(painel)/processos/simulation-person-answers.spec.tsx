import { fireEvent, render, screen } from '@testing-library/react';
import type { OpenStep } from '@/shared/api/process-simulation-contract';
import { SimulationStep } from './simulation-step';
import { openStep } from './simulation-test-kit';

interface RenderStepParams {
  readonly open: OpenStep;
  readonly busy?: boolean;
}

function renderStep({ open, busy = false }: RenderStepParams) {
  const onAct = vi.fn();
  render(<SimulationStep open={open} busy={busy} onAct={onAct} />);
  return onAct;
}

function button(name: string): HTMLButtonElement {
  return screen.getByRole('button', { name }) as HTMLButtonElement;
}

describe('SimulationStep: resposta de uma pessoa', () => {
  it('segue por uma das saídas da escolha', () => {
    const onAct = renderStep({
      open: openStep({
        step: 'aprovacao',
        token: 't2',
        kind: 'approval',
        resolution: 'choose',
        choices: [
          { id: 'approved', name: 'Aprovado' },
          { id: 'rejected', name: 'Rejeitado' },
        ],
      }),
    });

    fireEvent.change(screen.getByLabelText('Observação'), {
      target: { value: 'sem pendência' },
    });
    fireEvent.click(button('Seguir: Aprovado'));

    expect(onAct).toHaveBeenCalledWith({
      type: 'choose',
      step: 'aprovacao',
      token: 't2',
      exits: ['approved'],
      values: {},
      note: 'sem pendência',
    });
    expect(screen.queryByRole('button', { name: 'Concluir' })).toBeNull();
  });

  it('escolhe vários caminhos e aciona o evento de borda', () => {
    const onAct = renderStep({
      open: openStep({
        resolution: 'choose',
        multiple: true,
        choices: [
          { id: 'a', name: 'Jurídico' },
          { id: 'b', name: 'Fiscal' },
        ],
        exceptions: [
          {
            id: 'missing',
            name: 'Faltou',
            trigger: 'error',
            interrupting: true,
          },
        ],
      }),
    });

    const go = button('Seguir pelos marcados');
    expect(go.disabled).toBe(true);
    fireEvent.click(screen.getByLabelText('Jurídico'));
    fireEvent.click(screen.getByLabelText('Fiscal'));
    fireEvent.click(screen.getByLabelText('Fiscal'));
    fireEvent.click(go);
    fireEvent.click(button('Acionar evento de borda: Faltou'));

    expect(onAct.mock.calls).toEqual([
      [
        {
          type: 'choose',
          step: 'a',
          token: 't1',
          exits: ['a'],
          values: {},
          note: undefined,
        },
      ],
      [
        {
          type: 'raise',
          step: 'a',
          token: 't1',
          exception: 'missing',
          note: undefined,
        },
      ],
    ]);
    expect(
      screen.queryByRole('button', { name: 'Seguir: Jurídico' }),
    ).toBeNull();
  });

  it('desliga as ações enquanto um pedido corre', () => {
    renderStep({
      open: openStep({
        resolution: 'choose',
        multiple: true,
        choices: [{ id: 'a', name: 'Jurídico' }],
        exceptions: [
          {
            id: 'missing',
            name: 'Faltou',
            trigger: 'error',
            interrupting: true,
          },
        ],
      }),
      busy: true,
    });

    expect(button('Acionar evento de borda: Faltou').disabled).toBe(true);
    expect(button('Seguir pelos marcados').disabled).toBe(true);
  });
});
