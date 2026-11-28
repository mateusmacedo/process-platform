import { fireEvent, render, screen, within } from '@testing-library/react';

import type { RunEvent, RunEventKind } from '@/shared/process/run';

import { RunStepPanel, type RunStepPanelProps } from './run-step-panel';
import type { BlockInfo, StepDetails } from './step-details';

const block: BlockInfo = {
  nodeId: 'review',
  name: 'Analisar',
  kindLabel: 'Tarefa humana',
  mark: 'done',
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
    ['event', 'Falha', 'Exceção: Falha'],
    ['path-ended', undefined, 'Caminho encerrado'],
    ['finished', 'Concluído', 'Fim do processo: Concluído'],
    ['cancelled', undefined, 'Processo cancelado'],
    ['delegated', undefined, 'Entregue a um card filho'],
    ['rule', 'Prazo perto do fim.', 'Regra: Prazo perto do fim.'],
  ])('diz o registro %s da trilha de dentro da etapa', (kind, detail, text) => {
    renderPanel({ details: detailsWith({ events: [eventOf(kind, detail)] }) });

    // NOTE: o selo do bloco também diz "Concluída"; o registro é o que está na seção dele.
    const records = screen.getByRole('region', { name: 'Registros' });
    expect(within(records).getByText(text)).toBeTruthy();
  });

  it('deixa o registro sem hora quando o instante gravado é ilegível', () => {
    renderPanel({
      details: detailsWith({ events: [{ ...eventOf('step'), at: 'x' }] }),
    });

    const records = screen.getByRole('region', { name: 'Registros' });
    expect(records.querySelector('time')).toBeNull();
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
