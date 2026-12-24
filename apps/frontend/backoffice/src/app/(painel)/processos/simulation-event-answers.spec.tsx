import { fireEvent, render, screen } from '@testing-library/react';

import {
  EVENT_DECLARATIONS,
  SAMPLE_DECLARATIONS,
} from './model/declarations-test-kit';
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

describe('SimulationStep: escalação do processo chamado', () => {
  function renderSubprocess() {
    const onAct = vi.fn();
    render(
      <SimulationStep
        open={openStep({ kind: 'subprocess', resolution: null })}
        busy={false}
        onAct={onAct}
        declarations={EVENT_DECLARATIONS}
      />,
    );
    return onAct;
  }

  it('manda o código e a carga da escalação', () => {
    const onAct = renderSubprocess();

    type('Código da escalação', 'ATRASO');
    type('Motivo (obrigatório)', 'fila');
    fireEvent.click(screen.getByRole('button', { name: 'Informar escalação' }));

    expect(onAct).toHaveBeenCalledWith({
      type: 'child-escalated',
      step: 'a',
      token: 't1',
      code: 'ATRASO',
      values: { motivo: 'fila', urgente: false },
    });
  });
});

describe('SimulationStep: sinal recebido', () => {
  function renderListening(listened: readonly (string | null)[]) {
    const onAct = vi.fn();
    render(
      <SimulationStep
        open={openStep({ resolution: null })}
        busy={false}
        onAct={onAct}
        declarations={EVENT_DECLARATIONS}
        listened={listened}
      />,
    );
    return onAct;
  }

  const offered = () =>
    [...document.querySelectorAll('datalist option')].map((option) =>
      option.getAttribute('value'),
    );

  it('já vem com o único sinal escutado', () => {
    const onAct = renderListening(['aviso']);

    fireEvent.click(screen.getByRole('button', { name: 'Informar sinal' }));

    expect(onAct).toHaveBeenCalledWith({
      type: 'signal-received',
      step: 'a',
      token: 't1',
      signal: 'aviso',
    });
  });

  it('oferece os declarados quando a etapa escuta qualquer sinal', () => {
    renderListening(['aviso', null]);

    expect(offered()).toEqual(['aviso', 'pedido-pago']);
    expect(
      (screen.getByLabelText('Nome do sinal') as HTMLInputElement).value,
    ).toBe('');
  });

  it('não oferece o sinal à etapa que não escuta', () => {
    renderListening([]);

    expect(screen.queryByText('Sinal recebido')).toBeNull();
  });
});
