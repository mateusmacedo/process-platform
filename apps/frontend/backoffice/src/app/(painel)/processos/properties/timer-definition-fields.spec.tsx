import { fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';

import type { BlockKind } from '../model/blocks';
import {
  EMPTY_DECLARATIONS,
  type TimerEventDefinition,
} from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import {
  type PanelCommandsMock,
  panelCommandsMock,
} from './panel-commands-test-kit';
import { TimerDefinitionFields } from './timer-definition-fields';

type Times = Omit<TimerEventDefinition, 'id' | 'type'>;

interface HarnessProps {
  readonly kind: BlockKind;
  readonly times: Times;
  readonly issues: readonly ProcessIssue[];
  readonly commands: PanelCommandsMock;
}

/** O bloco com um sinal e um tempo, gravando o que os campos pedem. */
function Harness({ kind, times, issues, commands }: Readonly<HarnessProps>) {
  const graph = toProcessGraph({
    nodes: [
      {
        id: 'borda',
        type: kind,
        position: { x: 0, y: 0 },
        data: {
          label: 'Atrasou',
          eventDefinitions: [
            { id: 's', type: 'signal' },
            { id: 't', type: 'timer', ...times },
          ],
        },
      },
    ],
    edges: [],
  });
  const [node, setNode] = useState<ProcessNode>(graph.nodes[0]);
  commands.updateBlock.mockImplementation(({ patch }) =>
    setNode((current) => ({ ...current, data: { ...current.data, ...patch } })),
  );
  const timer = node.data.eventDefinitions?.[1] as TimerEventDefinition;
  return (
    <TimerDefinitionFields
      block={{
        node,
        graph,
        role: 'catch',
        types: ['timer'],
        declarations: EMPTY_DECLARATIONS,
        issues,
        commands,
      }}
      definition={timer}
      label="Tempo 1"
    />
  );
}

interface OpenBlockParams {
  readonly kind: BlockKind;
  readonly times: Times;
  readonly issues?: readonly ProcessIssue[];
}

function openBlock({ kind, times, issues = [] }: OpenBlockParams) {
  const commands = panelCommandsMock();
  render(
    <Harness kind={kind} times={times} issues={issues} commands={commands} />,
  );
  return commands;
}

/** O tempo na borda de uma atividade. */
function open(times: Times, issues: readonly ProcessIssue[] = []) {
  return openBlock({ kind: 'exception', times, issues });
}

function lastTimer(
  commands: PanelCommandsMock,
): TimerEventDefinition | undefined {
  const written =
    commands.updateBlock.mock.calls.at(-1)?.[0].patch.eventDefinitions?.[1];
  return written?.type === 'timer' ? written : undefined;
}

const kind = () =>
  screen.getByRole<HTMLSelectElement>('combobox', { name: 'Quando dispara' });
const written = () =>
  screen.getByRole<HTMLInputElement>('checkbox', {
    name: 'Escrever uma expressão',
  });
const expression = () =>
  screen.getByRole<HTMLInputElement>('textbox', { name: 'Expressão do tempo' });
const type = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });

function issueOf(code: string, severity: ProcessIssue['severity']) {
  return {
    key: `${code}:borda:t`,
    severity,
    nodeId: 'borda',
    itemId: 't',
    message: `Problema ${code}`,
  };
}

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe('TimerDefinitionFields: duração', () => {
  it('monta a duração pela quantidade e pela unidade, sem mexer nas outras definições', () => {
    const commands = open({ timeDuration: 'P2D' });

    type('Duração', '3');
    expect(lastTimer(commands)).toEqual({
      id: 't',
      type: 'timer',
      timeDuration: 'P3D',
    });
    type('Unidade de duração', 'weeks');

    expect(lastTimer(commands)?.timeDuration).toBe('P3W');
    expect(commands.updateBlock).toHaveBeenLastCalledWith({
      nodeId: 'borda',
      patch: {
        eventDefinitions: [
          { id: 's', type: 'signal' },
          { id: 't', type: 'timer', timeDuration: 'P3W' },
        ],
      },
      typing: 't.time',
    });
    expect(
      screen.getByText('A contagem começa quando a atividade começa.'),
    ).toBeDefined();
  });
});

describe('TimerDefinitionFields: fuso', () => {
  it('avisa que o fuso não vale fora do Início e o tira na primeira mudança', () => {
    const commands = open({ timeDuration: 'P2D', timeZone: 'Asia/Tokyo' }, [
      issueOf('timer-zone-not-allowed', 'error'),
    ]);

    expect(screen.getByText('Problema timer-zone-not-allowed')).toBeDefined();
    type('Duração', '3');

    expect(lastTimer(commands)).toEqual({
      id: 't',
      type: 'timer',
      timeDuration: 'P3D',
    });
  });
});

describe('TimerDefinitionFields: data', () => {
  it('troca a duração pela data, que nasce amanhã às 09:00 no fuso do navegador', () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    vi.setSystemTime(new Date(2026, 11, 25, 15, 30));
    vi.spyOn(Date.prototype, 'getTimezoneOffset').mockReturnValue(180);
    const commands = open({ timeDuration: 'P2D' });

    type('Quando dispara', 'date');

    expect(lastTimer(commands)).toEqual({
      id: 't',
      type: 'timer',
      timeDate: '2026-12-26T09:00-03:00',
    });
    type('Data e horário', '');
    type('Data e horário', '2027-01-31T18:00');
    expect(lastTimer(commands)?.timeDate).toBe('2027-01-31T18:00-03:00');
    expect(commands.updateBlock).toHaveBeenCalledTimes(2);
  });
});

describe('TimerDefinitionFields: repetição', () => {
  it('monta o intervalo e o número de vezes, que é opcional', () => {
    const commands = open({ timeCycle: 'R/PT1H' });

    expect(kind().value).toBe('cycle');
    type('Intervalo', '4');
    expect(lastTimer(commands)?.timeCycle).toBe('R/PT4H');
    fireEvent.click(
      screen.getByLabelText('Parar depois de um número de vezes'),
    );
    expect(lastTimer(commands)?.timeCycle).toBe('R3/PT4H');
    type('Número de vezes', '5');
    expect(lastTimer(commands)?.timeCycle).toBe('R5/PT4H');
    fireEvent.click(
      screen.getByLabelText('Parar depois de um número de vezes'),
    );

    expect(lastTimer(commands)?.timeCycle).toBe('R/PT4H');
  });

  it.each(['', '0', '1000000', '2,5'])(
    'segura no campo o número de vezes "%s", que não vale',
    (value) => {
      const commands = open({ timeCycle: 'R3/PT1H' });
      const times = screen.getByLabelText<HTMLInputElement>('Número de vezes');
      times.type = 'text';

      fireEvent.change(times, { target: { value } });

      expect(commands.updateBlock).not.toHaveBeenCalled();
      expect(screen.getByText(/número inteiro de 1 a 999999/)).toBeDefined();
      fireEvent.blur(times);
      expect(screen.queryByText(/número inteiro de 1 a 999999/)).toBeNull();
    },
  );
});

describe('TimerDefinitionFields: por escrito', () => {
  it('escreve uma expressão, mesmo quando ela passa por um texto que caberia nos campos', () => {
    const commands = open({ timeDuration: 'P2D' });

    fireEvent.click(written());
    expect(expression().value).toBe('P2D');
    type('Expressão do tempo', '"P" + etapas.pedido.prazo + "D"');
    expect(screen.getByText(/dá uma duração em ISO 8601/)).toBeDefined();
    type('Expressão do tempo', 'PT4H');

    expect(lastTimer(commands)?.timeDuration).toBe('PT4H');
    expect(expression().value).toBe('PT4H');
    expect(screen.getByText('Dispara após 4 horas.')).toBeDefined();
    fireEvent.click(written());
    expect(screen.getByLabelText<HTMLInputElement>('Duração').value).toBe('4');
  });

  it.each([
    [{ timeDuration: 'P1DT12H' }, 'Dispara após 1 dia e 12 horas.'],
    [{ timeCycle: 'R/P1M' }, 'Dispara a cada 1 mês.'],
  ])(
    'abre por escrito, com a leitura, o que os campos não dizem: %j',
    (times, reading) => {
      open(times);

      expect(written().checked).toBe(true);
      expect(screen.getByText(reading)).toBeDefined();
    },
  );

  it('volta aos campos com o tempo inicial quando a expressão não cabe neles', () => {
    const commands = open({ timeDuration: 'etapas.pedido.prazo' });

    fireEvent.click(written());

    expect(lastTimer(commands)?.timeDuration).toBe('PT1H');
    expect(written().checked).toBe(false);
  });

  it('volta aos campos ao trocar o jeito de disparar', () => {
    const commands = open({ timeDuration: 'etapas.pedido.prazo' });

    type('Quando dispara', 'cycle');

    expect(lastTimer(commands)).toEqual({
      id: 't',
      type: 'timer',
      timeCycle: 'R/PT1H',
    });
    expect(written().checked).toBe(false);
  });
});

describe('TimerDefinitionFields: no meio do fluxo', () => {
  it.each([
    ['timer', { timeDuration: 'P2D' }, /quando a execução chega a este bloco/],
    [
      'wait-event',
      { timeDate: '2027-01-31T18:00-03:00' },
      /Se a data já passou quando a execução chega aqui, ela segue na hora/,
    ],
    ['timer', { timeCycle: 'R3/P1D' }, /a espera vence uma vez só/],
  ] as const)(
    'explica em %s quando a espera vence: %j',
    (kind, times, help) => {
      openBlock({ kind, times });

      expect(screen.getByLabelText('Até quando esperar')).toBeDefined();
      expect(screen.getByText(help)).toBeDefined();
    },
  );

  it.each([
    [{ timeDuration: 'P1DT12H' }, 'Segue após 1 dia e 12 horas.'],
    [{ timeCycle: 'R/P1M' }, 'Segue na próxima vez: a cada 1 mês.'],
  ])('lê por extenso o que os campos não dizem: %j', (times, reading) => {
    openBlock({ kind: 'timer', times });

    expect(screen.getByText(reading)).toBeDefined();
  });

  it('a expressão lê as etapas anteriores', () => {
    openBlock({
      kind: 'timer',
      times: { timeDuration: 'etapas.pedido.prazo' },
    });

    expect(
      screen.getByText(/Com os dados das etapas anteriores, a expressão dá/),
    ).toBeDefined();
  });

  it('troca a duração por uma data sem deixar as duas', () => {
    const commands = openBlock({
      kind: 'timer',
      times: { timeDuration: 'P2D' },
    });

    type('Até quando esperar', 'date');

    expect(lastTimer(commands)?.timeDuration).toBeUndefined();
    expect(lastTimer(commands)?.timeDate).toBeDefined();
  });

  it('mostra no horário local a data sem fuso, que o serviço lê em UTC, e só a regrava quando a pessoa a altera', () => {
    vi.spyOn(Date.prototype, 'getTimezoneOffset').mockReturnValue(180);
    const commands = openBlock({
      kind: 'timer',
      times: { timeDate: '2026-12-01T09:00' },
    });
    const moment = screen.getByLabelText<HTMLInputElement>('Data e horário');

    expect(moment.value).toBe('2026-12-01T06:00');
    expect(commands.updateBlock).not.toHaveBeenCalled();
    type('Data e horário', '2026-12-01T10:00');

    expect(lastTimer(commands)?.timeDate).toBe('2026-12-01T10:00-03:00');
  });

  it('pede o tempo antes de a validação responder', () => {
    openBlock({ kind: 'timer', times: {} });

    expect(
      screen.getByText('Escolha até quando a execução espera.'),
    ).toBeDefined();
  });

  it.each(['timer-with-other-events', 'conflicting-timer-field'])(
    'mostra %s junto dos campos',
    (code) => {
      openBlock({
        kind: 'wait-event',
        times: { timeDuration: 'P2D' },
        issues: [issueOf(code, 'error')],
      });

      expect(screen.getByText(`Problema ${code}`).className).toContain(
        'invalid-feedback',
      );
    },
  );
});

describe('TimerDefinitionFields: problemas', () => {
  it('pede o tempo quando a definição não tem nenhum', () => {
    open({}, [issueOf('timer-without-time', 'error')]);

    expect(screen.getByText('Problema timer-without-time')).toBeDefined();
    expect(kind().value).toBe('');
    type('Quando dispara', 'duration');
    expect(screen.getByLabelText('Duração')).toBeDefined();
  });

  it('pede o tempo antes de a validação responder', () => {
    open({});

    expect(screen.getByText('Escolha quando o evento dispara.')).toBeDefined();
  });

  it.each([
    ['timer-with-many-times', 'error'],
    ['repeated-timer-definition', 'error'],
    ['timer-cycle-without-repetition', 'error'],
    ['timer-cycle-too-short', 'error'],
    ['timer-cycle-interrupting', 'warning'],
    ['repeated-boundary-declaration', 'error'],
  ] as const)('mostra %s junto dos campos', (code, severity) => {
    open({ timeCycle: 'R3/PT1H' }, [issueOf(code, severity)]);

    expect(screen.getByText(`Problema ${code}`).className).toContain(
      severity === 'error' ? 'invalid-feedback' : 'form-text',
    );
  });

  it.each(['timer-not-iso', 'timer-expression'])(
    'mostra %s na expressão',
    (code) => {
      open({ timeDate: 'etapas.sumiu.data' }, [issueOf(code, 'error')]);

      expect(expression().getAttribute('aria-describedby')).toBe(
        screen.getByText(`Problema ${code}`).id,
      );
    },
  );
});
