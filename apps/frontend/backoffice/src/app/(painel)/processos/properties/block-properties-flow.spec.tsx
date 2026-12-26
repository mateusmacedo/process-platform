import { fireEvent, screen } from '@testing-library/react';
import type { ProcessIssue } from '../model/issues';
import { block, decisionBranches, link } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

describe('BlockProperties: caminhos, eventos e subprocesso', () => {
  it('edita condição do ramo e caminho padrão da decisão', () => {
    const commands = renderBlock({
      graph: {
        nodes: [
          block({
            id: 'd',
            type: 'decision',
            data: { branches: decisionBranches },
          }),
        ],
        edges: [],
      },
      nodeId: 'd',
    });

    fireEvent.change(screen.getByLabelText('Condição do ramo Sim'), {
      target: { value: 'valor > 100' },
    });
    fireEvent.change(screen.getByLabelText('Caminho padrão'), {
      target: { value: 'no' },
    });

    expect(commands.updateBranch).toHaveBeenCalledWith({
      nodeId: 'd',
      branchId: 'yes',
      patch: { condition: 'valor > 100' },
    });
    expect(commands.setDefaultBranch).toHaveBeenCalledWith({
      nodeId: 'd',
      branchId: 'no',
    });
  });

  it('mostra a abertura e as chegadas esperadas da sincronização', () => {
    renderBlock({
      graph: {
        nodes: [
          block({
            id: 'split',
            type: 'parallel-split',
            data: { label: 'Dividir', branches: decisionBranches },
          }),
          block({
            id: 'join',
            type: 'parallel-join',
            data: { pairId: 'split' },
          }),
        ],
        edges: [],
      },
      nodeId: 'join',
    });

    expect(
      (screen.getByLabelText('Abertura correspondente') as HTMLSelectElement)
        .value,
    ).toBe('split');
    expect(screen.getByText('Chegadas esperadas de Dividir')).toBeTruthy();
    expect(screen.getByText('Sim')).toBeTruthy();
  });

  it('mostra só o campo do tempo escolhido no temporizador', () => {
    renderBlock({
      graph: {
        nodes: [
          block({
            id: 't',
            type: 'timer',
            data: {
              eventDefinitions: [
                {
                  id: 'd',
                  type: 'timer',
                  timeDate: '2027-01-31T18:00-03:00',
                },
              ],
            },
          }),
        ],
        edges: [],
      },
      nodeId: 't',
    });

    expect(screen.getByLabelText('Data e horário')).toBeTruthy();
    expect(screen.queryByLabelText('Duração')).toBeNull();
  });

  it('abre o subprocesso e leva ao elemento do problema', () => {
    const issue: ProcessIssue = {
      key: 'x',
      severity: 'warning',
      message: 'Sem objetivo.',
      nodeId: 'sub',
    };
    const commands = renderBlock({
      graph: { nodes: [block({ id: 'sub', type: 'subprocess' })], edges: [] },
      nodeId: 'sub',
      issues: [issue],
    });

    fireEvent.click(screen.getByRole('button', { name: 'Abrir subprocesso' }));
    fireEvent.click(screen.getByRole('button', { name: /Sem objetivo/ }));

    expect(commands.openSubprocess).toHaveBeenCalledWith('sub');
    expect(commands.focusIssue).toHaveBeenCalledWith(issue);
  });
});

describe('BlockProperties nos campos de relógio e de lista', () => {
  it('troca o temporizador para data e horário apagando a duração', () => {
    const commands = renderBlock({
      graph: {
        nodes: [
          block({
            id: 't',
            type: 'timer',
            data: {
              eventDefinitions: [
                { id: 'd', type: 'timer', timeDuration: 'P2D' },
              ],
            },
          }),
        ],
        edges: [],
      },
      nodeId: 't',
    });

    fireEvent.change(screen.getByLabelText('Até quando esperar'), {
      target: { value: 'date' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 't',
      patch: {
        eventDefinitions: [
          { id: 'd', type: 'timer', timeDate: expect.any(String) },
        ],
      },
      typing: null,
    });
  });

  it('grava o agendamento junto com o gatilho e não oferece texto livre de horário', () => {
    const commands = renderBlock({
      graph: { nodes: [block({ id: 's', type: 'start' })], edges: [] },
      nodeId: 's',
    });

    fireEvent.change(screen.getByLabelText('Gatilho'), {
      target: { value: 'schedule' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 's',
      patch: {
        trigger: 'schedule',
        schedule: { recurrence: 'daily', time: '09:00' },
        triggerMessage: undefined,
      },
    });
  });

  it('pede o nome do desfecho quando ele é Outro', () => {
    const commands = renderBlock({
      graph: {
        nodes: [block({ id: 'e', type: 'end', data: { outcome: 'other' } })],
        edges: [],
      },
      nodeId: 'e',
    });

    expect(screen.getByText('Dê um nome ao desfecho.')).toBeTruthy();
    fireEvent.change(screen.getByLabelText('Desfecho'), {
      target: { value: 'expired' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'e',
      patch: { outcome: 'expired', outcomeLabel: undefined },
    });
  });

  it('tira a condição do caminho padrão e avisa nome de ramo repetido', () => {
    renderBlock({
      graph: {
        nodes: [
          block({
            id: 'd',
            type: 'decision',
            data: {
              branches: [
                { id: 'a', label: 'Sim' },
                { id: 'b', label: 'sim' },
              ],
              defaultBranchId: 'a',
            },
          }),
        ],
        edges: [],
      },
      nodeId: 'd',
    });

    expect(screen.queryByLabelText('Condição do ramo Sim')).toBeNull();
    expect(screen.getByLabelText('Condição do ramo sim')).toBeTruthy();
    expect(screen.getByText('Já existe um ramo com este nome.')).toBeTruthy();
  });
});

describe('BlockProperties nos campos que dependem do modo', () => {
  it('mostra o agendamento do início agendado', () => {
    renderBlock({
      graph: {
        nodes: [
          block({
            id: 's',
            type: 'start',
            data: {
              trigger: 'schedule',
              schedule: { recurrence: 'daily', time: '07:00' },
            },
          }),
        ],
        edges: [],
      },
      nodeId: 's',
    });

    expect((screen.getByLabelText('Horário') as HTMLInputElement).value).toBe(
      '07:00',
    );
  });
});

describe('BlockProperties: borda de tempo', () => {
  const timed = {
    ...block({
      id: 'x',
      type: 'exception',
      data: {
        eventDefinitions: [{ id: 'd', type: 'timer', timeDuration: 'PT30M' }],
      },
    }),
    parentId: 'analyze',
  };

  it('oferece à expressão o que veio antes da atividade, e não o que ela produz', () => {
    renderBlock({
      graph: {
        nodes: [
          block({
            id: 'order',
            type: 'task',
            data: {
              label: 'Pedido',
              key: 'pedido',
              fields: [
                {
                  id: 'f',
                  type: 'number',
                  label: 'Prazo',
                  required: true,
                  key: 'prazo',
                },
              ],
            },
          }),
          block({
            id: 'analyze',
            type: 'human-task',
            data: {
              label: 'Analisar',
              key: 'analise',
              fields: [
                {
                  id: 'g',
                  type: 'text',
                  label: 'Nota',
                  required: true,
                  key: 'nota',
                },
              ],
            },
          }),
          timed,
        ],
        edges: [link({ source: 'order', target: 'analyze' })],
      },
      nodeId: 'x',
    });

    expect(screen.getByLabelText<HTMLInputElement>('Duração').value).toBe('30');
    expect(screen.getByText('etapas.pedido.prazo')).toBeDefined();
    expect(screen.queryByText('etapas.analise.nota')).toBeNull();
  });

  const analyze = block({ id: 'analyze', type: 'human-task' });
  const NO_DATA_BEFORE_ACTIVITY =
    'Nenhum bloco antes da atividade oferece dados para calcular o tempo.';

  it('diz que não há dado antes da atividade', () => {
    renderBlock({
      graph: { nodes: [analyze, timed], edges: [] },
      nodeId: 'x',
    });

    expect(screen.getByText(NO_DATA_BEFORE_ACTIVITY)).toBeDefined();
  });

  it('só fala dos dados na borda de tempo', () => {
    renderBlock({
      graph: {
        nodes: [analyze, { ...timed, data: { label: 'Falhou' } }],
        edges: [],
      },
      nodeId: 'x',
    });

    expect(screen.queryByText(NO_DATA_BEFORE_ACTIVITY)).toBeNull();
  });
});

describe('BlockProperties: problemas do evento de borda sem campo próprio', () => {
  it.each([
    [
      'detached-exception',
      'Falhou precisa estar preso a uma atividade: tarefa, aprovação, script, envio, recebimento, subprocesso ou para cada.',
    ],
    [
      'conflicting-exception-trigger',
      'Falhou: com um evento capturado, o gatilho não pode ser o prazo.',
    ],
  ])('mostra o texto do serviço na lista do bloco: %s', (code, message) => {
    const issue: ProcessIssue = {
      key: `${code}:x`,
      severity: 'error',
      message,
      nodeId: 'x',
    };
    const commands = renderBlock({
      graph: {
        nodes: [block({ id: 'x', type: 'exception' })],
        edges: [],
      },
      nodeId: 'x',
      issues: [issue],
    });

    fireEvent.click(
      screen.getByRole('button', { name: new RegExp(`${message}$`) }),
    );

    expect(commands.focusIssue).toHaveBeenCalledWith(issue);
  });
});

describe('BlockProperties: legenda da notação', () => {
  it.each([
    ['o Início manual', 'start', {}, 'BPMN: Evento de início'],
    [
      'o Início por mensagem',
      'start',
      { trigger: 'message' },
      'BPMN: Evento de início por mensagem',
    ],
    [
      'a exceção por erro que não interrompe',
      'exception',
      { interrupting: false },
      'Próprio da plataforma; no BPMN, o mais próximo é Evento de borda de erro',
    ],
    [
      'o Laço',
      'loop',
      {},
      'Próprio da plataforma; no BPMN, o mais próximo é Atividade em laço',
    ],
  ] as const)(
    'mostra o nome em BPMN conforme o bloco: %s',
    (_name, type, data, caption) => {
      renderBlock({
        graph: { nodes: [block({ id: 'n', type, data })], edges: [] },
        nodeId: 'n',
      });

      expect(screen.getByText(caption)).toBeTruthy();
    },
  );
});
