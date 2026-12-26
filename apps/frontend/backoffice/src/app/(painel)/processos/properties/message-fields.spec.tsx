import { fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';

import { DeclarationsProvider } from '../declarations-context';
import type { BlockData } from '../model/blocks';
import type { Declarations } from '../model/declarations';
import {
  CORRELATION_DECLARATIONS,
  EVENT_DECLARATIONS,
  SUBSCRIBED_DECLARATIONS,
} from '../model/declarations-test-kit';
import type { ProcessIssue } from '../model/issues';
import { STRUCTURED_DECLARATIONS } from '../model/structured-payload-test-kit';
import { block } from '../model/test-graph';
import { type ProcessNode, toProcessGraph } from '../process-graph';
import { MessageFields } from './message-fields';
import {
  type PanelCommandsMock,
  panelCommandsMock,
} from './panel-commands-test-kit';

const DECLARATIONS: Declarations = {
  ...EVENT_DECLARATIONS,
  messages: [
    ...EVENT_DECLARATIONS.messages,
    { id: 'm-aviso', name: 'aviso' },
    { id: 'm-vazia', name: '' },
  ],
};

interface OpenParams {
  readonly type: 'send-message' | 'receive-task';
  readonly data?: Partial<BlockData>;
  readonly issues?: readonly ProcessIssue[];
  readonly declarations?: Declarations;
}

interface HarnessProps extends Pick<OpenParams, 'issues' | 'declarations'> {
  readonly initial: ProcessNode;
  readonly commands: PanelCommandsMock;
}

function Harness({
  initial,
  issues = [],
  declarations = DECLARATIONS,
  commands,
}: Readonly<HarnessProps>) {
  const [node, setNode] = useState(initial);
  commands.updateBlock.mockImplementation(({ patch }) =>
    setNode((current) => ({
      ...current,
      data: { ...current.data, ...patch },
    })),
  );
  return (
    <DeclarationsProvider value={declarations}>
      <MessageFields node={node} issues={issues} commands={commands} />
    </DeclarationsProvider>
  );
}

function open({
  type,
  data,
  issues,
  declarations,
}: OpenParams): PanelCommandsMock {
  const commands = panelCommandsMock();
  const graph = toProcessGraph({
    nodes: [block({ id: 'n', type, data: { label: 'Pedido', ...data } })],
    edges: [],
  });
  render(
    <Harness
      initial={graph.nodes[0]}
      issues={issues}
      declarations={declarations}
      commands={commands}
    />,
  );
  return commands;
}

function lastPatch(commands: PanelCommandsMock) {
  return commands.updateBlock.mock.calls.at(-1)?.[0].patch;
}

const choice = () => screen.getByRole('combobox', { name: 'Mensagem' });
const choose = (value: string) =>
  fireEvent.change(choice(), { target: { value } });
const click = (name: string) =>
  fireEvent.click(screen.getByRole('button', { name }));

function issue(code: string, itemId?: string): ProcessIssue {
  const suffix = itemId === undefined ? '' : `:${itemId}`;
  return {
    key: `${code}:n${suffix}`,
    severity: 'error',
    nodeId: 'n',
    itemId,
    message: `Problema de ${code}.`,
  };
}

describe('MessageFields: envio', () => {
  it('começa sem mensagem, escolhe uma e preenche os campos dela', () => {
    const commands = open({ type: 'send-message' });

    expect(
      within(choice()).getByText('Sem mensagem: o bloco executa uma atividade'),
    ).toBeDefined();
    expect(
      screen.queryByRole('group', { name: 'Dados da mensagem' }),
    ).toBeNull();
    choose('m-pedido');
    fireEvent.change(screen.getByLabelText('Motivo (obrigatório)'), {
      target: { value: 'etapas.a.b' },
    });

    expect(lastPatch(commands)?.messageRef).toBe('m-pedido');
    expect(commands.setActivityInput).toHaveBeenCalledWith({
      nodeId: 'n',
      key: 'motivo',
      expression: 'etapas.a.b',
    });
  });

  it('diz que a mensagem sem estrutura não leva dados e volta à atividade', () => {
    const commands = open({
      type: 'send-message',
      data: { messageRef: 'm-aviso' },
    });

    expect(screen.getByText(/A mensagem não leva dados/)).toBeDefined();
    choose('');

    expect(lastPatch(commands)).toHaveProperty('messageRef', undefined);
  });

  it('preenche o objeto e a lista da mensagem com uma expressão cada', () => {
    const commands = open({
      type: 'send-message',
      data: { messageRef: 'm-pedido' },
      declarations: STRUCTURED_DECLARATIONS,
    });
    const list = screen.getByLabelText('Itens');

    expect(screen.getByText(/com um objeto por item, como \[/)).toBeDefined();
    expect(list.getAttribute('aria-describedby')).not.toBeNull();
    fireEvent.change(list, { target: { value: 'etapas.compra.itens' } });

    expect(commands.setActivityInput).toHaveBeenCalledWith({
      nodeId: 'n',
      key: 'itens',
      expression: 'etapas.compra.itens',
    });
    expect(screen.getByLabelText('Cliente')).toBeDefined();
  });

  it('mostra o problema do objeto no lugar da ajuda dele', () => {
    open({
      type: 'send-message',
      data: {
        messageRef: 'm-pedido',
        inputMappings: [{ id: 'i-1', key: 'cliente', expression: '???' }],
      },
      issues: [issue('payload-expression', 'i-1')],
      declarations: STRUCTURED_DECLARATIONS,
    });

    expect(screen.getByText('Problema de payload-expression.')).toBeDefined();
    expect(screen.queryByText(/devolve o objeto inteiro/)).toBeNull();
  });

  it('mostra a expressão do campo que saiu da estrutura e a remove', () => {
    const commands = open({
      type: 'send-message',
      data: {
        messageRef: 'm-aviso',
        inputMappings: [{ id: 'i-1', key: 'velho', expression: '1' }],
      },
    });

    expect(
      screen.getByText('"velho" não é um campo da mensagem: 1'),
    ).toBeDefined();
    click('Remover a expressão de velho');

    expect(lastPatch(commands)).toHaveProperty('inputMappings', undefined);
  });

  it('tira a atividade quando o bloco tem as duas', () => {
    const commands = open({
      type: 'send-message',
      data: { messageRef: 'm-pedido', activityType: 'email.send.v1' },
      issues: [issue('message-with-activity')],
    });

    expect(
      screen.getByText('Problema de message-with-activity.'),
    ).toBeDefined();
    click('Ficar só com a mensagem');

    expect(lastPatch(commands)).toMatchObject({ messageRef: 'm-pedido' });
    expect(lastPatch(commands)).toHaveProperty('activityType', undefined);
    expect(
      screen.queryByRole('button', { name: 'Ficar só com a mensagem' }),
    ).toBeNull();
  });

  it('põe o problema no campo que falta e na expressão errada', () => {
    open({
      type: 'send-message',
      data: {
        messageRef: 'm-pedido',
        inputMappings: [{ id: 'i-1', key: 'valor', expression: '???' }],
      },
      issues: [
        issue('missing-payload-property', 'motivo'),
        issue('payload-expression', 'i-1'),
      ],
    });

    expect(
      screen
        .getByLabelText('Motivo (obrigatório)')
        .getAttribute('aria-invalid'),
    ).toBe('true');
    expect(screen.getByLabelText('valor').getAttribute('aria-invalid')).toBe(
      'true',
    );
    expect(screen.getByText('Problema de payload-expression.')).toBeDefined();
  });
});

describe('MessageFields: recebimento', () => {
  it('pede a mensagem e mostra o que a validação aponta', () => {
    open({
      type: 'receive-task',
      issues: [issue('missing-message-reference')],
    });

    expect(within(choice()).getByText('Escolha a mensagem')).toBeDefined();
    expect(choice().getAttribute('aria-invalid')).toBe('true');
    expect(
      screen.getByText('Problema de missing-message-reference.'),
    ).toBeDefined();
    expect(
      screen.queryByLabelText('Chave dos dados recebidos (opcional)'),
    ).toBeNull();
  });

  it('grava a chave dos dados, com o formato conferido, e a apaga', () => {
    const commands = open({
      type: 'receive-task',
      data: { messageRef: 'm-pedido' },
    });
    const key = screen.getByLabelText('Chave dos dados recebidos (opcional)');

    expect(screen.getByText(/sem ela, eles não saem/)).toBeDefined();
    fireEvent.change(key, { target: { value: 'pedido' } });
    expect(screen.getByText(/etapas\.pedido\.motivo/)).toBeDefined();
    fireEvent.change(key, { target: { value: 'Ruim' } });
    expect(screen.getByText(/letras minúsculas/)).toBeDefined();
    fireEvent.change(key, { target: { value: '' } });

    expect(lastPatch(commands)).toEqual({ outputKey: undefined });
  });

  it('dá como exemplo o caminho por dentro do objeto da mensagem', () => {
    const cliente = {
      type: 'object' as const,
      properties: { nome: { type: 'string' as const } },
    };
    open({
      type: 'receive-task',
      data: { messageRef: 'm-pedido', outputKey: 'pedido' },
      declarations: {
        ...STRUCTURED_DECLARATIONS,
        itemDefinitions: [
          {
            id: 'pedido_invalido',
            structure: { type: 'object', properties: { cliente } },
          },
        ],
      },
    });

    expect(screen.getByText(/etapas\.pedido\.cliente\.nome/)).toBeDefined();
  });

  it('continua mostrando a chave da mensagem que ficou sem estrutura', () => {
    open({
      type: 'receive-task',
      data: { messageRef: 'm-aviso', outputKey: 'aviso' },
      issues: [issue('event-output-without-structure')],
    });

    expect(
      screen.getByText('Problema de event-output-without-structure.'),
    ).toBeDefined();
  });

  it('mostra a mensagem sem nome e a que não existe mais', () => {
    open({
      type: 'receive-task',
      data: { messageRef: 'sumiu' },
      issues: [issue('unknown-message')],
    });

    expect(within(choice()).getByText('Mensagem sem nome')).toBeDefined();
    expect(within(choice()).getByText('Mensagem que não existe')).toBeDefined();
    expect(screen.getByText('Problema de unknown-message.')).toBeDefined();
  });

  it('cria uma mensagem para a tarefa sem sair das propriedades', () => {
    const commands = open({ type: 'receive-task' });

    click('Nova mensagem');
    click('Cancelar');
    click('Nova mensagem');
    fireEvent.change(screen.getByLabelText('Nome da mensagem nova'), {
      target: { value: 'pedido.criado' },
    });
    click('Criar e usar');

    expect(commands.createDeclarationFor).toHaveBeenCalledWith({
      nodeId: 'n',
      type: 'message',
      name: 'pedido.criado',
      code: '',
    });
    expect(screen.queryByRole('button', { name: 'Criar e usar' })).toBeNull();
  });
});

describe('MessageFields: critério da espera', () => {
  const data = { messageRef: 'm-pedido' };

  it('na tarefa de recebimento, diz que a espera é por predicado quando os dados calculam a chave', () => {
    open({ type: 'receive-task', data, declarations: SUBSCRIBED_DECLARATIONS });

    expect(screen.getByText(/^Esta espera é por predicado/)).toBeDefined();
  });

  it('diz que ela é por chave quando nenhuma chave da mensagem tem assinatura', () => {
    open({
      type: 'receive-task',
      data,
      declarations: CORRELATION_DECLARATIONS,
    });

    expect(screen.getByText(/^Esta espera é por chave/)).toBeDefined();
  });

  it('não diz nada no envio', () => {
    open({ type: 'send-message', data, declarations: SUBSCRIBED_DECLARATIONS });

    expect(screen.queryByText(/^Esta espera/)).toBeNull();
  });
});
