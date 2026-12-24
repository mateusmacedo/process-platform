import { fireEvent, screen } from '@testing-library/react';
import type { ProcessIssue } from '../model/issues';
import { block, decisionBranches } from '../model/test-graph';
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

  it('mostra só o campo do modo escolhido no temporizador', () => {
    renderBlock({
      graph: {
        nodes: [
          block({ id: 't', type: 'timer', data: { timerMode: 'until' } }),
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
              timerMode: 'duration',
              duration: { amount: 2, unit: 'days' },
            },
          }),
        ],
        edges: [],
      },
      nodeId: 't',
    });

    fireEvent.change(screen.getByLabelText('Tipo de espera'), {
      target: { value: 'until' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 't',
      patch: expect.objectContaining({
        timerMode: 'until',
        duration: undefined,
      }),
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

  it('mostra o tempo limite da exceção por tempo esgotado', () => {
    renderBlock({
      graph: {
        nodes: [
          block({
            id: 'x',
            type: 'exception',
            data: {
              exceptionTrigger: 'timeout',
              timeout: { amount: 30, unit: 'minutes' },
            },
          }),
        ],
        edges: [],
      },
      nodeId: 'x',
    });

    expect(
      (screen.getByLabelText('Tempo limite') as HTMLInputElement).value,
    ).toBe('30');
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
