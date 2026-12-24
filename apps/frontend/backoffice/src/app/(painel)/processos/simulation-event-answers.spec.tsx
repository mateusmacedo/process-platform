import { fireEvent, render, screen } from '@testing-library/react';

import { SAMPLE_DECLARATIONS } from './model/declarations-test-kit';
import { SimulationStep } from './simulation-step';
import { openStep } from './simulation-test-kit';

function renderActivity(onAct = vi.fn(), busy = false) {
  render(
    <SimulationStep
      open={openStep({ waiting: 'activity', resolution: null })}
      busy={busy}
      onAct={onAct}
      declarations={SAMPLE_DECLARATIONS}
    />,
  );
  return onAct;
}

const type = (label: string | RegExp, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });

const fail = () =>
  fireEvent.click(screen.getByRole('button', { name: 'Informar falha' }));

describe('SimulationStep: falha da atividade', () => {
  it('manda o código e a carga no tipo de cada campo', () => {
    const onAct = renderActivity();

    type('Código da falha', ' PED_INVALIDO ');
    type('Motivo (obrigatório)', 'sem saldo');
    type('valor', '12.5');
    fireEvent.click(screen.getByRole('checkbox', { name: 'Urgente' }));
    type('origem', 'loja');
    fail();

    expect(onAct).toHaveBeenCalledWith({
      type: 'activity-failed',
      step: 'a',
      token: 't1',
      code: 'PED_INVALIDO',
      values: {
        motivo: 'sem saldo',
        valor: 12.5,
        urgente: true,
        origem: 'loja',
      },
    });
  });

  it('não manda carga para o código sem estrutura', () => {
    const onAct = renderActivity();

    type('Código da falha', 'SEM_ESTOQUE');
    fail();

    expect(onAct).toHaveBeenCalledWith({
      type: 'activity-failed',
      step: 'a',
      token: 't1',
      code: 'SEM_ESTOQUE',
    });
  });

  it('oferece os códigos declarados e espera um código', () => {
    renderActivity();

    const options = [...document.querySelectorAll('datalist option')];

    expect(options.map((option) => option.getAttribute('value'))).toEqual([
      'PED_INVALIDO',
      'SEM_ESTOQUE',
    ]);
    expect(
      screen
        .getByRole('button', { name: 'Informar falha' })
        .hasAttribute('disabled'),
    ).toBe(true);
  });
});

describe('SimulationStep: erro sem captura', () => {
  it('confirma o fim do caminho com a observação', () => {
    const onAct = vi.fn();
    render(
      <SimulationStep
        open={openStep({
          state: 'failed',
          waiting: null,
          resolution: null,
          name: 'Falhou',
        })}
        busy={false}
        onAct={onAct}
      />,
    );

    type('Observação', 'ok');
    fireEvent.click(screen.getByRole('button', { name: 'Confirmar erro' }));

    expect(screen.getByText(/O erro não foi capturado/)).toBeDefined();
    expect(onAct).toHaveBeenCalledWith({
      type: 'complete',
      step: 'a',
      token: 't1',
      note: 'ok',
    });
  });
});
