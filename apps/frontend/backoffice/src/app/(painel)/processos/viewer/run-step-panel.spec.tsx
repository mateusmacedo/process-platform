import { fireEvent, render, screen, within } from '@testing-library/react';

import type { RunEvent, RunEventKind } from '@/shared/process/step-marks';

import { RunStepPanel, type RunStepPanelProps } from './run-step-panel';
import type { BlockInfo, StepDetails } from './step-details';

const block: BlockInfo = {
  nodeId: 'review',
  name: 'Analisar',
  kindLabel: 'Tarefa humana',
  mark: 'done',
  outOfFlow: false,
  reads: [],
  writes: [],
  incoming: [
    {
      edgeId: 'e1',
      nodeId: 'choice',
      name: 'Aprovado?',
      label: 'Sim',
      taken: true,
    },
  ],
  outgoing: [
    { edgeId: 'e2', nodeId: 'end', name: 'Fim', label: '', taken: false },
  ],
  exceptions: [],
};

function eventOf(kind: RunEventKind, detail?: string): RunEvent {
  return { at: '2026-11-26T12:00:00.000Z', kind, label: 'Analisar', detail };
}

function detailsWith(overrides: Partial<StepDetails> = {}): StepDetails {
  return {
    stepRef: 'review',
    name: 'Analisar',
    state: 'done',
    entries: [],
    events: [],
    ...overrides,
  };
}

function renderPanel(overrides: Partial<RunStepPanelProps> = {}) {
  const handlers = {
    onSelectBlock: vi.fn(),
    onOpenStep: vi.fn(),
    onClose: vi.fn(),
  };
  render(
    <RunStepPanel block={block} touched={[]} {...handlers} {...overrides} />,
  );
  return handlers;
}

// NOTE: o selo do bloco também diz "Concluída"; o registro é o que está na seção dele.
function recordedText(text: string) {
  const records = screen.getByRole('region', { name: 'Registros' });
  return within(records).getByText(text);
}

describe('RunStepPanel: dados', () => {
  const dataLink = (name: string) => ({
    edgeId: `e-${name}`,
    nodeId: `n-${name}`,
    name,
    label: '',
    taken: false,
  });

  it('mostra o que a etapa lê e grava, com o atalho para o objeto', () => {
    const { onSelectBlock } = renderPanel({
      block: {
        ...block,
        reads: [dataLink('Pedido')],
        writes: [dataLink('Recibos')],
      },
    });
    const reads = screen.getByRole('region', { name: 'Lê' });
    const writes = screen.getByRole('region', { name: 'Grava' });

    fireEvent.click(within(reads).getByRole('button', { name: 'Pedido' }));

    expect(within(writes).getByText('Recibos')).toBeTruthy();
    expect(onSelectBlock).toHaveBeenCalledWith('n-Pedido');
  });

  it('diz do objeto quem o lê e quem o grava, e que a execução não passa por ele', () => {
    renderPanel({
      block: {
        ...block,
        mark: undefined,
        outOfFlow: true,
        incoming: [],
        outgoing: [],
        reads: [dataLink('Pagar')],
        writes: [dataLink('Conferir')],
      },
    });

    expect(screen.getByRole('region', { name: 'Lido por' })).toBeTruthy();
    expect(screen.getByRole('region', { name: 'Gravado por' })).toBeTruthy();
    expect(
      screen.getByText(
        'A execução não passa por este bloco: ele só documenta o processo.',
      ),
    ).toBeTruthy();
  });
});

describe('RunStepPanel', () => {
  it('mostra os dados que a etapa deixou e quem agiu, quando e com que observação', () => {
    renderPanel({
      details: detailsWith({
        entries: [{ label: 'Valor', value: '3200' }],
        events: [
          {
            ...eventOf('approval', 'Aprovado'),
            by: 'Carla Nunes',
            note: 'Cabe no orçamento.',
          },
        ],
      }),
    });

    const data = screen.getByRole('region', { name: 'Dados da etapa' });
    const records = screen.getByRole('region', { name: 'Registros' });
    expect(within(data).getByText('Valor')).toBeTruthy();
    expect(within(data).getByText('3200')).toBeTruthy();
    expect(within(records).getByText('Parecer: Aprovado')).toBeTruthy();
    expect(records.textContent).toContain('por Carla Nunes');
    expect(within(records).getByText('Cabe no orçamento.')).toBeTruthy();
    expect(records.querySelector('time')?.getAttribute('dateTime')).toBe(
      '2026-11-26T12:00:00.000Z',
    );
  });

  it.each<[RunEventKind, string | undefined, string]>([
    ['started', undefined, 'Processo iniciado'],
    ['step', undefined, 'Concluída'],
    ['step', 'antes do previsto', 'Concluída: antes do previsto'],
    ['choice', 'Urgente', 'Caminho escolhido: Urgente'],
    ['event', 'Falha', 'Evento de borda acionado: Falha'],
    [
      'boundary-triggered',
      'Avisar pelo tempo',
      'Evento de borda disparado: Avisar pelo tempo',
    ],
    ['path-ended', undefined, 'Caminho encerrado'],
    [
      'terminated',
      '1 etapa aberta foi encerrada.',
      'Término, encerrou tudo: 1 etapa aberta foi encerrada.',
    ],
    ['withdrawn', undefined, 'Encerrada por um Fim com término'],
    ['finished', 'Concluído', 'Fim do processo: Concluído'],
    ['cancelled', undefined, 'Processo cancelado'],
    ['delegated', undefined, 'Entregue a um card filho'],
    ['rule', 'Prazo perto do fim.', 'Regra: Prazo perto do fim.'],
  ])('diz o registro %s da trilha de dentro da etapa', (kind, detail, text) => {
    renderPanel({ details: detailsWith({ events: [eventOf(kind, detail)] }) });

    expect(recordedText(text)).toBeTruthy();
  });

  it('deixa o registro sem hora quando o instante gravado é ilegível', () => {
    renderPanel({
      details: detailsWith({ events: [{ ...eventOf('step'), at: 'x' }] }),
    });

    const records = screen.getByRole('region', { name: 'Registros' });
    expect(records.querySelector('time')).toBeNull();
  });

  it('diz cada passagem pelo Laço no registro da etapa', () => {
    renderPanel({
      details: detailsWith({ events: [eventOf('loop', 'passagem 2 de 3')] }),
    });

    expect(recordedText('Passagem pelo laço: passagem 2 de 3')).toBeTruthy();
  });

  it('lista os itens do "para cada" em curso na ordem da lista de origem', () => {
    renderPanel({
      details: detailsWith({
        state: 'active',
        openItems: [
          { index: 2, value: 'C' },
          { index: 0, value: 'A' },
        ],
        progress: { done: 1, total: 12 },
      }),
    });

    const items = screen.getByRole('region', { name: 'Itens em curso' });
    expect(
      within(items)
        .getAllByRole('listitem')
        .map((item) => item.textContent),
    ).toEqual(['Item 1 de 12: A', 'Item 3 de 12: C']);
  });

  it('não mostra a seção dos itens na etapa sem item em curso', () => {
    renderPanel({ details: detailsWith() });

    expect(screen.queryByRole('region', { name: 'Itens em curso' })).toBeNull();
  });

  it('diz quando a etapa ainda não deixou dados nem registros', () => {
    renderPanel({ details: detailsWith() });

    expect(
      screen.getByText(
        'A execução ainda não deixou dados nem registros nesta etapa.',
      ),
    ).toBeTruthy();
  });

  it('o bloco que não é etapa só mostra onde está e as ligações dele', () => {
    renderPanel();

    expect(screen.queryByRole('region', { name: 'Dados da etapa' })).toBeNull();
    expect(screen.queryByText(/ainda não deixou dados/)).toBeNull();
    expect(screen.getByRole('region', { name: 'Chega de' })).toBeTruthy();
  });

  it('leva a seleção ao bloco ligado e diz o ramo e o caminho percorrido', () => {
    const handlers = renderPanel();
    const from = screen.getByRole('region', { name: 'Chega de' });

    expect(from.textContent).toContain('Sim');
    expect(from.textContent).toContain('percorrido');
    fireEvent.click(within(from).getByRole('button', { name: 'Aprovado?' }));
    fireEvent.click(screen.getByRole('button', { name: 'Fim' }));

    expect(handlers.onSelectBlock.mock.calls).toEqual([['choice'], ['end']]);
  });

  it('lista as exceções da etapa com o gatilho, o desvio da execução e para onde cada uma leva', () => {
    const handlers = renderPanel({
      block: {
        ...block,
        exceptions: [
          {
            nodeId: 'late',
            name: 'Sem resposta',
            trigger: 'Tempo: após 3 dias',
            raised: true,
            leadsTo: ['Escalar', 'Avisar'],
          },
          {
            nodeId: 'broken',
            name: 'Falha',
            trigger: 'Erro técnico',
            raised: false,
            leadsTo: [],
          },
        ],
      },
    });
    const list = screen.getByRole('region', {
      name: 'Eventos de borda desta etapa',
    });
    const [late, broken] = within(list).getAllByRole('listitem');

    expect(late?.textContent).toBe(
      'Sem resposta · Tempo: após 3 dias · acionadoLeva a Escalar, Avisar',
    );
    expect(broken?.textContent).toBe('Falha · Erro técnico');
    fireEvent.click(within(list).getByRole('button', { name: 'Falha' }));

    expect(handlers.onSelectBlock).toHaveBeenCalledWith('broken');
  });

  it('não mostra a lista de eventos de borda na etapa que não tem nenhum', () => {
    renderPanel();

    expect(screen.queryByText('Eventos de borda desta etapa')).toBeNull();
    expect(screen.queryByText('Preso à etapa:')).toBeNull();
  });

  it('diz a que etapa o evento de borda selecionado está preso e leva a seleção a ela', () => {
    const handlers = renderPanel({
      block: {
        nodeId: 'late',
        name: 'Sem resposta',
        kindLabel: 'Evento de borda',
        mark: 'raised',
        outOfFlow: false,
        incoming: [],
        outgoing: [],
        reads: [],
        writes: [],
        owner: { nodeId: 'review', name: 'Analisar' },
        exceptions: [],
      },
    });

    expect(screen.getByText('Preso à etapa:')).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Analisar' }));

    expect(handlers.onSelectBlock).toHaveBeenCalledWith('review');
  });

  it('fecha os detalhes pelo botão', () => {
    const handlers = renderPanel();

    fireEvent.click(
      screen.getByRole('button', { name: 'Fechar os detalhes do bloco' }),
    );

    expect(handlers.onClose).toHaveBeenCalled();
  });

  it('sem bloco selecionado, lista as etapas tocadas com o estado e leva a cada uma', () => {
    const handlers = renderPanel({
      block: null,
      touched: [
        detailsWith({ stepRef: 'start', name: 'Início' }),
        detailsWith({
          stepRef: 'payment/pay-check',
          name: 'Conferir',
          state: 'active',
        }),
        detailsWith({ stepRef: 'old', name: 'Antiga', state: undefined }),
      ],
    });
    const index = screen.getByRole('complementary', {
      name: 'Etapas da execução',
    });

    expect(within(index).getByText('Etapa atual')).toBeTruthy();
    fireEvent.click(within(index).getByRole('button', { name: 'Conferir' }));

    expect(handlers.onOpenStep).toHaveBeenCalledWith('payment/pay-check');
  });

  it('sem bloco selecionado e sem etapa tocada, diz que a execução não passou por nenhuma', () => {
    renderPanel({ block: null });

    expect(
      screen.getByText('A execução ainda não passou por nenhuma etapa.'),
    ).toBeTruthy();
  });
});

describe('RunStepPanel: temporizador', () => {
  it('mostra quando vence o temporizador em curso na etapa', () => {
    renderPanel({
      details: detailsWith({
        state: 'active',
        timerDueAts: ['2026-12-12T09:00:00.000Z'],
      }),
    });

    const timer = screen.getByRole('region', { name: 'Temporizador' });

    expect(within(timer).getByText('Vence em')).toBeTruthy();
    expect(
      timer.querySelector('time[datetime="2026-12-12T09:00:00.000Z"]'),
    ).not.toBeNull();
  });

  it('lista cada vencimento quando a etapa tem mais de um temporizador', () => {
    renderPanel({
      details: detailsWith({
        state: 'active',
        timerDueAts: ['2026-12-12T09:00:00.000Z', '2026-12-20T09:00:00.000Z'],
      }),
    });

    const timer = screen.getByRole('region', { name: 'Temporizador' });

    expect(within(timer).getAllByRole('listitem')).toHaveLength(2);
  });

  it('sem temporizador na etapa, não mostra a seção', () => {
    renderPanel({ details: detailsWith({ state: 'active' }) });

    expect(screen.queryByRole('region', { name: 'Temporizador' })).toBeNull();
  });

  it('avisa que a espera de um tempo ficou com uma pessoa', () => {
    renderPanel({
      block: { ...block, timed: true, mark: 'active' },
      details: detailsWith({ state: 'active', waitsPerson: true }),
    });

    const timer = screen.getByRole('region', { name: 'Temporizador' });

    expect(
      within(timer).getByText(
        /^Esta espera ficou com uma pessoa: não deu para calcular o tempo dela/,
      ),
    ).toBeTruthy();
    expect(within(timer).queryByRole('list')).toBeNull();
  });

  it.each([
    { timed: true, waitsPerson: undefined },
    { timed: false, waitsPerson: true },
  ])(
    'não avisa quando o tempo corre ou quando a etapa já é de uma pessoa ($timed, $waitsPerson)',
    ({ timed, waitsPerson }) => {
      renderPanel({
        block: { ...block, timed, mark: 'active' },
        details: detailsWith({ state: 'active', waitsPerson }),
      });

      expect(
        screen.queryByText(/^Esta espera ficou com uma pessoa/),
      ).toBeNull();
    },
  );
});

describe('RunStepPanel: sinal', () => {
  const WAIT = {
    activationId: 'token-3',
    eventName: 'pagamento-confirmado',
    dueAt: '2026-12-12T09:00:00.000Z',
  };

  it('mostra o evento esperado e o prazo, e abre o registro do sinal da etapa', () => {
    const onRegisterSignal = vi.fn();
    renderPanel({
      details: detailsWith({ state: 'active', signalWaits: [WAIT] }),
      onRegisterSignal,
    });

    const signal = screen.getByRole('region', { name: 'Sinal' });

    expect(
      within(signal).getByText(
        /Espera o evento "pagamento-confirmado"\. Prazo:/,
      ),
    ).toBeTruthy();
    expect(
      signal.querySelector('time[datetime="2026-12-12T09:00:00.000Z"]'),
    ).not.toBeNull();
    fireEvent.click(
      within(signal).getByRole('button', { name: 'Registrar sinal' }),
    );
    expect(onRegisterSignal).toHaveBeenCalledWith(WAIT);
  });

  it('sem permissão para registrar, só informa a espera', () => {
    renderPanel({
      details: detailsWith({ state: 'active', signalWaits: [WAIT] }),
    });

    const signal = screen.getByRole('region', { name: 'Sinal' });

    expect(within(signal).getByText(/Espera o evento/)).toBeTruthy();
    expect(within(signal).queryByRole('button')).toBeNull();
  });

  it('lista cada espera por sinal da etapa', () => {
    renderPanel({
      details: detailsWith({
        state: 'active',
        signalWaits: [WAIT, { activationId: 'token-4' }],
      }),
      onRegisterSignal: vi.fn(),
    });

    const signal = screen.getByRole('region', { name: 'Sinal' });

    expect(within(signal).getAllByRole('listitem')).toHaveLength(2);
    expect(within(signal).getByText('Espera um sinal.')).toBeTruthy();
  });

  it('sem espera por sinal na etapa, não mostra a seção', () => {
    renderPanel({ details: detailsWith({ state: 'active' }) });

    expect(screen.queryByRole('region', { name: 'Sinal' })).toBeNull();
  });
});
