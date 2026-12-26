import { fireEvent, render, screen, within } from '@testing-library/react';

import type { Declarations } from './model/declarations';
import {
  EVENT_DECLARATIONS,
  SAMPLE_DECLARATIONS,
} from './model/declarations-test-kit';
import { STRUCTURED_DECLARATIONS } from './model/structured-payload-test-kit';
import type { AwaitedMessage, MessageDelivery } from './simulation-delivery';
import { SimulationStep } from './simulation-step';
import { openStep } from './simulation-test-kit';

interface RenderActivityParams {
  readonly busy?: boolean;
  readonly declarations?: Declarations;
}

function renderActivity(
  onAct = vi.fn(),
  {
    busy = false,
    declarations = SAMPLE_DECLARATIONS,
  }: RenderActivityParams = {},
) {
  render(
    <SimulationStep
      open={openStep({ waiting: 'activity', resolution: null })}
      busy={busy}
      onAct={onAct}
      declarations={declarations}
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

  it('leva na carga o objeto e a lista de objetos que a pessoa montou', () => {
    const onAct = renderActivity(vi.fn(), {
      declarations: STRUCTURED_DECLARATIONS,
    });

    type('Código da falha', 'PED_INVALIDO');
    type('Motivo (obrigatório)', 'sem saldo');
    type('Nome (obrigatório)', 'Ana');
    fireEvent.click(
      within(screen.getByRole('group', { name: 'Itens' })).getByRole('button', {
        name: 'Acrescentar item',
      }),
    );
    type('Produto (obrigatório)', 'Caixa');
    fail();

    expect(onAct).toHaveBeenCalledWith(
      expect.objectContaining({
        code: 'PED_INVALIDO',
        values: {
          motivo: 'sem saldo',
          cliente: { nome: 'Ana', vip: false },
          itens: [{ produto: 'Caixa' }],
        },
      }),
    );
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

describe('SimulationStep: mensagem recebida', () => {
  const OWN: AwaitedMessage = {
    exception: null,
    messageName: 'pedido.recebido',
  };
  const ON_BOUNDARY: AwaitedMessage = {
    exception: 'borda',
    messageName: 'aviso',
  };

  function renderAwaiting(
    awaited: readonly AwaitedMessage[],
    delivery?: MessageDelivery,
  ) {
    const onAct = vi.fn();
    render(
      <SimulationStep
        open={openStep({ waiting: 'message', resolution: null })}
        busy={false}
        onAct={onAct}
        declarations={EVENT_DECLARATIONS}
        awaited={awaited}
        delivery={delivery}
      />,
    );
    return onAct;
  }

  const inform = () =>
    fireEvent.click(screen.getByRole('button', { name: 'Informar mensagem' }));
  const withoutName = () =>
    screen.queryByRole('button', { name: 'Mensagem recebida' });

  it('entrega a mensagem que a etapa espera, com os dados dela', () => {
    const onAct = renderAwaiting([OWN]);

    type('Motivo (obrigatório)', 'novo');
    type('valor', '7');
    inform();

    expect(onAct).toHaveBeenCalledWith({
      type: 'message-received',
      step: 'a',
      token: 't1',
      message: 'pedido.recebido',
      values: { motivo: 'novo', valor: 7, urgente: false },
    });
    expect(withoutName()).toBeNull();
  });

  it('entrega a mensagem de uma borda, sem dados quando ela não tem estrutura', () => {
    const onAct = renderAwaiting([ON_BOUNDARY]);

    inform();

    expect(onAct).toHaveBeenCalledWith({
      type: 'message-received',
      step: 'a',
      token: 't1',
      message: 'aviso',
    });
    expect(withoutName()).not.toBeNull();
  });

  it('diz todas as esperas que a mensagem alcança e responde a cada uma, a começar por esta', () => {
    const others = [
      openStep({ token: 't2', step: 'b', name: 'Etapa B' }),
      openStep({
        token: 't3',
        step: 'c',
        name: 'Etapa C',
        item: { index: 1, value: 'Caixa' },
      }),
    ];
    const deliver = vi.fn();
    const onAct = renderAwaiting([ON_BOUNDARY], {
      recipientsOf: () => [others[0], openStep(), others[1]],
      deliver,
    });

    expect(
      screen.getByText(
        'Pelos dados do processo, a mensagem chega a todas estas esperas: Etapa B; Etapa A; Etapa C, Item 2: Caixa.',
      ),
    ).toBeTruthy();
    inform();

    const answer = { type: 'message-received', message: 'aviso' };
    expect(deliver).toHaveBeenCalledWith([
      { ...answer, step: 'a', token: 't1' },
      { ...answer, step: 'b', token: 't2' },
      { ...answer, step: 'c', token: 't3' },
    ]);
    expect(onAct).not.toHaveBeenCalled();
  });

  it('responde só a esta etapa quando ela é a única que a mensagem alcança', () => {
    const deliver = vi.fn();
    const onAct = renderAwaiting([ON_BOUNDARY], {
      recipientsOf: () => [openStep()],
      deliver,
    });

    inform();

    expect(screen.queryByText(/chega a todas estas esperas/)).toBeNull();
    expect(deliver).not.toHaveBeenCalled();
    expect(onAct).toHaveBeenCalledTimes(1);
  });

  it('pede o nome quando há mais de uma mensagem esperada', () => {
    renderAwaiting([OWN, ON_BOUNDARY]);

    expect(
      (screen.getByLabelText('Nome da mensagem') as HTMLInputElement).value,
    ).toBe('');
  });

  it('sem mensagem declarada, vale a resposta sem nome', () => {
    renderAwaiting([]);

    expect(withoutName()).not.toBeNull();
    expect(
      screen.queryByRole('button', { name: 'Informar mensagem' }),
    ).toBeNull();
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
