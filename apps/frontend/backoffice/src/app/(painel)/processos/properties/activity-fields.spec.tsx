import { fireEvent, screen } from '@testing-library/react';
import { vi } from 'vitest';

import type { ActivityChoices } from '../activity-choices';
import {
  ERP_CONNECTION,
  MAIL_CONNECTION,
  readyChoices,
} from '../activity-choices-test-kit';
import {
  MISSING_ACTIVITY,
  MISSING_CONNECTION,
  UNKNOWN_ACTIVITY,
} from '../activity-problems';
import type { BlockData, Graph } from '../model/blocks';
import { block } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

interface SingleBlockParams {
  readonly type: string;
  readonly data?: Partial<BlockData>;
}

function singleBlock({ type, data }: SingleBlockParams): Graph {
  return {
    nodes: [block({ id: 'call', type, data: { label: 'Registrar', ...data } })],
    edges: [],
  };
}

function optionTexts(label: string): string[] {
  const select = screen.getByLabelText(label) as HTMLSelectElement;
  return [...select.options].map((option) => option.text);
}

describe('ActivityFields: atividade', () => {
  it('oferece à tarefa automatizada a versão mais nova de cada atividade e pede a escolha', () => {
    renderBlock({
      graph: singleBlock({ type: 'automated-task' }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    expect(optionTexts('Atividade')).toEqual([
      'Escolha a atividade',
      'Requisição HTTP (versão 2)',
      'Enviar e-mail (versão 1)',
    ]);
    expect(screen.getByText(MISSING_ACTIVITY)).toBeTruthy();
    expect(screen.queryByLabelText('Conexão')).toBeNull();
  });

  it('oferece ao envio de mensagem só as atividades de mensagem', () => {
    renderBlock({
      graph: singleBlock({ type: 'send-message' }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    expect(optionTexts('Atividade')).toEqual([
      'Escolha a atividade',
      'Enviar e-mail (versão 1)',
    ]);
  });

  it('troca a atividade mantendo a conexão que serve e as expressões dos campos que continuam', () => {
    const commands = renderBlock({
      graph: singleBlock({
        type: 'automated-task',
        data: {
          activityType: 'http.request.v1',
          connectionId: 'c-erp',
          inputMappings: [
            { id: 'i1', key: 'method', expression: '"POST"' },
            { id: 'i2', key: 'body', expression: '"{}"' },
          ],
        },
      }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    fireEvent.change(screen.getByLabelText('Atividade'), {
      target: { value: 'http.request.v2' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'call',
      patch: {
        activityType: 'http.request.v2',
        connectionId: 'c-erp',
        inputMappings: [{ id: 'i1', key: 'method', expression: '"POST"' }],
      },
    });
  });

  it('mostra a descrição da atividade escolhida', () => {
    renderBlock({
      graph: singleBlock({
        type: 'automated-task',
        data: { activityType: 'http.request.v1' },
      }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    expect(
      screen.getByText('Chama um endereço da conexão HTTP do espaço.'),
    ).toBeTruthy();
  });

  it('aponta a atividade fora do catálogo e mantém o valor gravado na lista', () => {
    renderBlock({
      graph: singleBlock({
        type: 'automated-task',
        data: { activityType: 'http.request.v9' },
      }),
      nodeId: 'call',
      choices: readyChoices(),
    });

    const select = screen.getByLabelText('Atividade') as HTMLSelectElement;
    expect(select.value).toBe('http.request.v9');
    expect(screen.getByText(UNKNOWN_ACTIVITY)).toBeTruthy();
  });

  it('mostra a espera do catálogo', () => {
    renderBlock({
      graph: singleBlock({ type: 'automated-task' }),
      nodeId: 'call',
      choices: { ...readyChoices(), activities: { kind: 'loading' } },
    });

    expect(screen.getByText('Carregando as atividades…')).toBeTruthy();
    expect(screen.queryByLabelText('Atividade')).toBeNull();
  });

  it('mostra a falha do catálogo e lê de novo a pedido', () => {
    const retry = vi.fn();
    const failing: ActivityChoices = {
      ...readyChoices(),
      activities: { kind: 'failed', message: 'Tente de novo.', retry },
    };
    renderBlock({
      graph: singleBlock({ type: 'automated-task' }),
      nodeId: 'call',
      choices: failing,
    });

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível carregar as atividades. Tente de novo.',
    );
    expect(retry).toHaveBeenCalledTimes(1);
  });
});

describe('ActivityFields: conexão', () => {
  const httpBlock = singleBlock({
    type: 'automated-task',
    data: { activityType: 'http.request.v1' },
  });

  it('oferece só as conexões do tipo da atividade e grava a escolhida', () => {
    const commands = renderBlock({
      graph: httpBlock,
      nodeId: 'call',
      choices: readyChoices(),
    });

    expect(optionTexts('Conexão')).toEqual(['Escolha a conexão', 'ERP']);
    expect(screen.getByText(MISSING_CONNECTION)).toBeTruthy();
    fireEvent.change(screen.getByLabelText('Conexão'), {
      target: { value: 'c-erp' },
    });

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'call',
      patch: { connectionId: 'c-erp' },
    });
  });

  it('sem conexão do tipo da atividade, aponta o caminho para criar uma', () => {
    renderBlock({
      graph: httpBlock,
      nodeId: 'call',
      choices: readyChoices({ connections: [MAIL_CONNECTION] }),
    });

    expect(screen.queryByLabelText('Conexão')).toBeNull();
    expect(
      screen.getByText(/Nenhuma conexão HTTP neste espaço/).textContent,
    ).toBe('Nenhuma conexão HTTP neste espaço. Crie uma em Conexões.');
    expect(
      screen.getByRole('link', { name: 'Conexões' }).getAttribute('href'),
    ).toBe('/administracao/conexoes');
  });

  it('mostra a recusa da leitura das conexões, sem derrubar a escolha da atividade', () => {
    const retry = vi.fn();
    renderBlock({
      graph: httpBlock,
      nodeId: 'call',
      choices: {
        ...readyChoices(),
        connections: {
          kind: 'failed',
          message:
            'Você não tem permissão para esta operação nas conexões deste espaço.',
          retry,
        },
      },
    });

    expect(screen.getByLabelText('Atividade')).toBeTruthy();
    expect(screen.getByRole('alert').textContent).toContain(
      'Não foi possível carregar as conexões. Você não tem permissão para esta operação nas conexões deste espaço.',
    );
  });

  it('mantém na lista a conexão gravada que não serve mais', () => {
    renderBlock({
      graph: singleBlock({
        type: 'automated-task',
        data: { activityType: 'http.request.v1', connectionId: 'c-mail' },
      }),
      nodeId: 'call',
      choices: readyChoices({ connections: [ERP_CONNECTION, MAIL_CONNECTION] }),
    });

    const select = screen.getByLabelText('Conexão') as HTMLSelectElement;
    expect(select.value).toBe('c-mail');
    expect(
      screen.getByText(
        'Esta conexão não é do tipo que a atividade usa. Escolha outra.',
      ),
    ).toBeTruthy();
  });
});
