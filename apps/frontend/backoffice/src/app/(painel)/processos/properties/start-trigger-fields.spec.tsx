import { fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';

import type { BlockCatalog } from '../block-catalog';
import { BlockCatalogProvider } from '../block-catalog-context';
import { SERVICE_BLOCK_CATALOG } from '../block-catalog-test-kit';
import { DeclarationsProvider } from '../declarations-context';
import type { BlockData } from '../model/blocks';
import {
  type Declarations,
  EMPTY_DECLARATIONS,
  type TimerEventDefinition,
} from '../model/declarations';
import {
  CORRELATION_DECLARATIONS,
  EVENT_DECLARATIONS,
} from '../model/declarations-test-kit';
import type { ProcessIssue } from '../model/issues';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { BlockEvents } from './block-events';
import {
  type PanelCommandsMock,
  panelCommandsMock,
} from './panel-commands-test-kit';

interface OpenStartParams {
  readonly data?: Partial<BlockData>;
  readonly declarations?: Declarations;
  readonly issues?: readonly ProcessIssue[];
  readonly nested?: boolean;
  readonly catalog?: BlockCatalog;
}

interface HarnessProps extends OpenStartParams {
  readonly commands: PanelCommandsMock;
}

/** O Início nas propriedades, gravando o que os campos pedem. */
function Harness(props: Readonly<HarnessProps>) {
  const { data, declarations = EMPTY_DECLARATIONS, commands } = props;
  const graph = toProcessGraph({
    nodes: [
      {
        id: 's',
        type: 'start',
        position: { x: 0, y: 0 },
        data: { label: 'Início', ...data },
      },
    ],
    edges: [],
  });
  const [node, setNode] = useState<ProcessNode>(graph.nodes[0]);
  commands.updateBlock.mockImplementation(({ patch }) =>
    setNode((current) => ({ ...current, data: { ...current.data, ...patch } })),
  );
  return (
    <BlockCatalogProvider value={props.catalog ?? SERVICE_BLOCK_CATALOG}>
      <DeclarationsProvider value={declarations}>
        <BlockEvents
          node={node}
          graph={graph}
          issues={props.issues ?? []}
          commands={commands}
          nested={props.nested}
        />
      </DeclarationsProvider>
    </BlockCatalogProvider>
  );
}

function openStart(params: OpenStartParams = {}): PanelCommandsMock {
  const commands = panelCommandsMock();
  commands.createId.mockReturnValue('d-novo');
  render(<Harness {...params} commands={commands} />);
  return commands;
}

const trigger = () =>
  screen.getByRole<HTMLSelectElement>('combobox', { name: 'Gatilho' });
const change = (label: string, value: string) =>
  fireEvent.change(screen.getByLabelText(label), { target: { value } });
const lastPatch = (commands: PanelCommandsMock) =>
  commands.updateBlock.mock.calls.at(-1)?.[0].patch;
const lastTimer = (commands: PanelCommandsMock) =>
  lastPatch(commands)?.eventDefinitions?.[0] as TimerEventDefinition;

function timed(times: Omit<TimerEventDefinition, 'id' | 'type'>) {
  return { eventDefinitions: [{ id: 't', type: 'timer' as const, ...times }] };
}

interface IssueParams {
  readonly code: string;
  readonly itemId?: string;
}

function issueOf({ code, itemId }: IssueParams): ProcessIssue {
  return {
    key: itemId === undefined ? `${code}:s` : `${code}:s:${itemId}`,
    severity: 'error',
    nodeId: 's',
    itemId,
    message: `Problema ${code}`,
  };
}

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] });
  vi.setSystemTime(new Date(2026, 11, 25, 15, 30));
  vi.spyOn(Intl.DateTimeFormat.prototype, 'resolvedOptions').mockReturnValue({
    timeZone: 'America/Sao_Paulo',
  } as Intl.ResolvedDateTimeFormatOptions);
});

afterEach(() => {
  vi.useRealTimers();
  vi.restoreAllMocks();
});

describe('gatilho do Início', () => {
  it('oferece nenhum, tempo, sinal e mensagem, e diz quem começa o processo sem gatilho', () => {
    openStart();

    const options = within(trigger()).getAllByRole('option');
    expect(options.map((option) => option.textContent)).toEqual([
      'Sem gatilho: início manual ou por coluna',
      'Tempo',
      'Sinal',
      'Mensagem',
    ]);
    expect(trigger().value).toBe('none');
    expect(screen.getByText(/^Uma pessoa inicia o processo/)).toBeDefined();
  });

  it('põe o tempo no fuso do navegador e diz o que falta para começar sozinho', () => {
    const commands = openStart({ data: { trigger: 'manual' } });

    change('Gatilho', 'timer');

    expect(lastPatch(commands)).toMatchObject({
      trigger: undefined,
      eventDefinitions: [
        {
          id: 'd-novo',
          type: 'timer',
          timeCycle: 'R/2026-12-26T09:00/P1D',
          timeZone: 'America/Sao_Paulo',
        },
      ],
    });
    expect(screen.getByText(/tem um vínculo por evento com ela/)).toBeDefined();
  });

  it('volta a não ter gatilho', () => {
    const commands = openStart({ data: timed({ timeCycle: 'R/P1D' }) });

    change('Gatilho', 'none');

    expect(lastPatch(commands)).toMatchObject({
      trigger: 'manual',
      eventDefinitions: undefined,
    });
    expect(trigger().value).toBe('none');
  });

  it('pede um sinal, e nunca qualquer um', () => {
    openStart({ declarations: EVENT_DECLARATIONS });

    change('Gatilho', 'signal');

    const signal = screen.getByRole<HTMLSelectElement>('combobox', {
      name: 'Sinal 1',
    });
    expect(signal.options[0]?.textContent).toBe('Escolha o sinal');
    expect(within(signal).queryByText('Qualquer sinal')).toBeNull();
  });

  it('captura os dados da mensagem escolhida por uma chave', () => {
    const commands = openStart({ declarations: EVENT_DECLARATIONS });

    change('Gatilho', 'message');
    fireEvent.change(screen.getByRole('combobox', { name: 'Mensagem 1' }), {
      target: { value: 'm-pedido' },
    });

    expect(lastPatch(commands)?.eventDefinitions).toEqual([
      { id: 'd-novo', type: 'message', messageRef: 'm-pedido' },
    ]);
    expect(lastPatch(commands)?.eventOutputs).toEqual([
      { definitionId: 'd-novo', key: 'pedido_recebido' },
    ]);
    expect(screen.getByLabelText('Chave dos dados capturados')).toBeDefined();
    expect(
      screen.getByText(/^Cada mensagem que chega começa uma execução nova/),
    ).toBeDefined();
  });

  it('diz que a mensagem com chave segue para a execução que já a tem', () => {
    openStart({
      declarations: CORRELATION_DECLARATIONS,
      data: {
        eventDefinitions: [
          { id: 'd', type: 'message', messageRef: 'm-pedido' },
        ],
      },
    });

    expect(
      screen.getByText(/^A mensagem com a chave de uma execução aberta/),
    ).toBeDefined();
  });

  it.each([
    'start-with-many-events',
    'conflicting-start-trigger',
    'start-event-in-subprocess',
  ])('mostra o problema %s junto do gatilho', (code) => {
    openStart({
      data: timed({ timeCycle: 'R/P1D' }),
      issues: [issueOf({ code })],
    });

    expect(screen.getByText(`Problema ${code}`)).toBeDefined();
  });

  it.each([
    ['missing-signal-reference', 'signal'],
    ['missing-message-reference', 'message'],
  ] as const)('mostra o problema %s na escolha que falta', (code, type) => {
    openStart({
      data: { eventDefinitions: [{ id: 'd', type }] },
      issues: [issueOf({ code, itemId: 'd' })],
    });

    expect(screen.getByText(`Problema ${code}`)).toBeDefined();
  });

  it('deixa tirar um a um os eventos que sobram de um documento importado', () => {
    const commands = openStart({
      declarations: EVENT_DECLARATIONS,
      data: {
        eventDefinitions: [{ id: 'd-1', type: 'message' }],
        eventDefinitionRefs: ['r-pago'],
      },
    });

    fireEvent.click(screen.getByRole('button', { name: 'Remover o sinal 2' }));

    expect(lastPatch(commands)).toMatchObject({
      eventDefinitions: [{ id: 'd-1', type: 'message' }],
      eventDefinitionRefs: undefined,
    });
  });

  it('no subprocesso, diz que não há gatilho e só deixa tirar o que veio importado', () => {
    openStart({ nested: true, data: timed({ timeCycle: 'R/P1D' }) });

    expect(within(trigger()).getAllByRole('option')).toHaveLength(1);
    fireEvent.click(screen.getByRole('button', { name: 'Remover o tempo 1' }));

    expect(screen.queryByRole('combobox', { name: 'Gatilho' })).toBeNull();
    expect(
      screen.getByText(/^O Início de um subprocesso não tem gatilho/),
    ).toBeDefined();
  });

  it('espera o catálogo do serviço para oferecer os gatilhos', () => {
    openStart({ catalog: { kind: 'loading' } });

    expect(screen.queryByRole('combobox', { name: 'Gatilho' })).toBeNull();
    expect(screen.getByText('Carregando os eventos do bloco…')).toBeDefined();
  });
});

describe('gatilho do formato antigo', () => {
  const OLD_SCHEDULE = {
    trigger: 'schedule',
    schedule: { recurrence: 'daily', time: '09:00' },
  } as const;

  it('diz que ele não começa o processo e o converte quando a pessoa pede', () => {
    const commands = openStart({ data: OLD_SCHEDULE });

    expect(trigger().value).toBe('none');
    expect(screen.getByText('Todos os dias às 09:00')).toBeDefined();
    expect(commands.updateBlock).not.toHaveBeenCalled();

    fireEvent.click(
      screen.getByRole('button', { name: 'Converter para começar sozinho' }),
    );

    expect(lastTimer(commands)).toEqual({
      id: 'd-novo',
      type: 'timer',
      timeCycle: 'R/2026-12-26T09:00/P1D',
      timeZone: 'America/Sao_Paulo',
    });
    expect(screen.queryByText('Todos os dias às 09:00')).toBeNull();
  });

  it('declara a mensagem que o processo ainda não tem, no mesmo passo', () => {
    const commands = openStart({
      data: { trigger: 'message', triggerMessage: 'Pedido novo' },
    });

    fireEvent.click(
      screen.getByRole('button', { name: 'Converter para começar sozinho' }),
    );

    expect(commands.updateBlock).not.toHaveBeenCalled();
    expect(commands.createDeclarationFor).toHaveBeenCalledWith({
      nodeId: 's',
      definitionId: 'd-novo',
      type: 'message',
      name: 'Pedido novo',
      code: '',
      patch: expect.objectContaining({
        trigger: undefined,
        eventDefinitions: [{ id: 'd-novo', type: 'message' }],
      }),
    });
  });

  it('tira só o gatilho antigo de um Início que já tem o evento', () => {
    const commands = openStart({
      data: { ...OLD_SCHEDULE, ...timed({ timeCycle: 'R/P1D' }) },
    });

    expect(
      screen.queryByRole('button', { name: 'Converter para começar sozinho' }),
    ).toBeNull();
    fireEvent.click(
      screen.getByRole('button', { name: 'Tirar o gatilho antigo' }),
    );

    expect(lastPatch(commands)).toEqual({
      trigger: undefined,
      schedule: undefined,
      triggerMessage: undefined,
    });
    expect(trigger().value).toBe('timer');
  });
});

describe('tempo do Início', () => {
  it('não oferece duração', () => {
    openStart({ data: timed({ timeCycle: 'R/P1D' }) });

    const kinds = screen.getByRole('combobox', { name: 'Quando começa' });
    expect(
      within(kinds)
        .getAllByRole('option')
        .map((option) => option.textContent),
    ).toEqual(['De tempos em tempos', 'Uma vez, numa data e horário']);
  });

  it('grava a data sem deslocamento, que o fuso escolhido lê', () => {
    const commands = openStart({
      data: timed({ timeCycle: 'R/P1D', timeZone: 'Asia/Tokyo' }),
    });

    change('Quando começa', 'date');
    change('Data e horário', '');
    change('Data e horário', '2027-01-31T18:00');

    expect(lastTimer(commands)).toEqual({
      id: 't',
      type: 'timer',
      timeDate: '2027-01-31T18:00',
      timeZone: 'Asia/Tokyo',
    });
  });

  it('monta a repetição: a primeira vez, o intervalo, o mês e o número de vezes', () => {
    const commands = openStart({
      data: timed({ timeCycle: 'R/2027-01-31T09:00/P1D' }),
    });

    change('Primeira vez', '2027-02-01T08:00');
    change('Intervalo', '2');
    expect(lastTimer(commands).timeCycle).toBe('R/2027-02-01T08:00/P2D');

    change('Repetição', 'month');
    expect(lastTimer(commands).timeCycle).toBe('R/2027-02-01T08:00/P1M');
    expect(screen.queryByLabelText('Intervalo')).toBeNull();

    change('Repetição', 'interval');
    fireEvent.click(
      screen.getByLabelText('Parar depois de um número de vezes'),
    );
    change('Número de vezes', '5');
    fireEvent.click(screen.getByLabelText('Começar numa data e horário'));
    expect(lastTimer(commands).timeCycle).toBe('R5/PT1H');
    expect(
      screen.getByText('A contagem começa quando o vínculo é ativado.'),
    ).toBeDefined();

    fireEvent.click(screen.getByLabelText('Começar numa data e horário'));
    expect(lastTimer(commands).timeCycle).toBe('R5/2026-12-26T09:00/PT1H');
  });

  it('troca o fuso sem mexer no tempo, e mostra o UTC quando ele falta', () => {
    const commands = openStart({ data: timed({ timeCycle: 'R/P1D' }) });
    const zone = screen.getByRole<HTMLSelectElement>('combobox', {
      name: 'Fuso horário',
    });

    expect(zone.value).toBe('UTC');
    change('Fuso horário', 'America/Manaus');

    expect(lastTimer(commands)).toEqual({
      id: 't',
      type: 'timer',
      timeCycle: 'R/P1D',
      timeZone: 'America/Manaus',
    });
  });

  it('mostra por escrito o que os campos não dizem e volta aos campos', () => {
    const commands = openStart({
      data: timed({ timeDate: '2027-01-31T18:00-03:00' }),
    });

    expect(screen.getByLabelText('Expressão do tempo')).toBeDefined();
    fireEvent.click(screen.getByLabelText('Escrever uma expressão'));

    expect(lastTimer(commands).timeDate).toBe('2026-12-26T09:00');
    expect(screen.getByLabelText('Data e horário')).toBeDefined();
  });

  it.each(['timer-duration-not-allowed', 'timer-without-time'])(
    'mostra o problema %s no lugar do tempo que falta',
    (code) => {
      openStart({
        data: timed({ timeDuration: 'P1D' }),
        issues: [issueOf({ code, itemId: 't' })],
      });

      expect(screen.getByText(`Problema ${code}`)).toBeDefined();
      change('Quando começa', 'cycle');
      expect(screen.getByLabelText('Primeira vez')).toBeDefined();
    },
  );

  it('sem tempo e sem problema apontado, pede a escolha', () => {
    openStart({ data: timed({}) });

    expect(screen.getByText('Escolha quando o processo começa.')).toBeDefined();
  });

  it('mostra o fuso desconhecido junto do fuso', () => {
    openStart({
      data: timed({ timeCycle: 'R/P1D', timeZone: 'Marte/Olympus' }),
      issues: [issueOf({ code: 'timer-unknown-zone', itemId: 't' })],
    });

    expect(
      screen.getByRole('combobox', { name: 'Fuso horário' }).ariaInvalid,
    ).toBe('true');
    expect(screen.getByText('Problema timer-unknown-zone')).toBeDefined();
  });
});
