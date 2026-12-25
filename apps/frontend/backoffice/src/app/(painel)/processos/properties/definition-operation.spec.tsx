import { fireEvent, render, screen, within } from '@testing-library/react';
import { useState } from 'react';

import { openDefinitionsTab } from '../definitions/definitions-test-kit';
import type {
  Declarations,
  EventRole,
  MessageEventDefinition,
} from '../model/declarations';
import { SERVICE_DECLARATIONS } from '../model/declarations-test-kit';
import type { ProcessIssue } from '../model/issues';
import { messageOperation } from '../model/operation-refs';
import { block } from '../model/test-graph';
import { toProcessGraph } from '../process-graph';
import { EventDefinitions } from './event-definitions';
import {
  type PanelCommandsMock,
  panelCommandsMock,
} from './panel-commands-test-kit';

const LABEL = 'Operação do serviço da mensagem 1';

interface OpenEventParams {
  readonly role: EventRole;
  readonly definition?: Partial<MessageEventDefinition>;
  /** As demais definições de mensagem do evento, depois da primeira. */
  readonly others?: readonly MessageEventDefinition[];
  readonly issues?: readonly ProcessIssue[];
}

interface HarnessProps extends OpenEventParams {
  readonly commands: PanelCommandsMock;
}

function Harness({
  role,
  definition,
  others = [],
  issues = [],
  commands,
}: Readonly<HarnessProps>) {
  const [graph, setGraph] = useState(() =>
    toProcessGraph({
      nodes: [
        block({
          id: 'ev',
          type: role === 'throw' ? 'end' : 'wait-event',
          data: {
            label: 'Evento',
            eventDefinitions: [
              { id: 'd-1', type: 'message', ...definition },
              ...others,
            ],
          },
        }),
      ],
      edges: [],
    }),
  );
  const [node] = graph.nodes;
  commands.updateBlock.mockImplementation(({ patch }) =>
    setGraph((current) => ({
      ...current,
      nodes: current.nodes.map((item) => ({
        ...item,
        data: { ...item.data, ...patch },
      })),
    })),
  );
  return node === undefined ? null : (
    <EventDefinitions
      block={{
        node,
        graph,
        role,
        types: ['message'],
        declarations: SERVICE_DECLARATIONS,
        issues,
        commands,
      }}
    />
  );
}

function openEvent(params: OpenEventParams): PanelCommandsMock {
  const commands = panelCommandsMock();
  render(<Harness {...params} commands={commands} />);
  return commands;
}

const select = (name: string) =>
  screen.getByRole<HTMLSelectElement>('combobox', { name });
const change = (name: string, value: string) =>
  fireEvent.change(select(name), { target: { value } });
const definitions = (commands: PanelCommandsMock) =>
  commands.updateBlock.mock.calls.at(-1)?.[0].patch.eventDefinitions;

describe('operação da definição de mensagem contida no evento', () => {
  it('oferece as declaradas e a da mensagem, e diz qual vale sem escolha', () => {
    openEvent({ role: 'catch', definition: { messageRef: 'm-aviso' } });

    const groups = within(select(LABEL)).getAllByRole('group');
    expect(groups.map((group) => group.getAttribute('label'))).toEqual([
      'Estoque',
      'Cobrança',
      'Mensagens da plataforma',
    ]);
    expect(
      screen.getByRole('combobox', {
        name: LABEL,
        description: 'Sem escolha, vale "aviso", de "Mensagens da plataforma".',
      }),
    ).toBeTruthy();
  });

  it('ao lançar, traz a mensagem de entrada e diz que é a plataforma que publica', () => {
    const commands = openEvent({ role: 'throw' });

    change(LABEL, 'o-reservar');

    expect(definitions(commands)).toEqual([
      {
        id: 'd-1',
        type: 'message',
        messageRef: 'm-pedido',
        operationRef: 'o-reservar',
      },
    ]);
    expect(
      screen.getByText('É a plataforma que publica a mensagem da operação.'),
    ).toBeTruthy();
  });

  it('trocar a mensagem troca a operação da plataforma escolhida', () => {
    const commands = openEvent({
      role: 'catch',
      definition: {
        messageRef: 'm-pedido',
        operationRef: messageOperation('m-pedido'),
      },
    });

    change('Mensagem 1', 'm-aviso');

    expect(definitions(commands)).toEqual([
      {
        id: 'd-1',
        type: 'message',
        messageRef: 'm-aviso',
        operationRef: messageOperation('m-aviso'),
      },
    ]);
  });

  it.each([
    ['unknown-operation', 'Evento: a operação escolhida não existe.'],
    [
      'operation-not-message',
      'Evento: a operação de uma atividade do catálogo não recebe nem lança uma mensagem declarada.',
    ],
    [
      'operation-message-mismatch',
      'Evento: a mensagem escolhida não é a de entrada nem a de saída da operação.',
    ],
  ])('mostra %s só na escolha da definição que o tem', (code, message) => {
    openEvent({
      role: 'catch',
      definition: { messageRef: 'm-pedido' },
      others: [
        {
          id: 'd-2',
          type: 'message',
          messageRef: 'm-aviso',
          operationRef: 'o-reservar',
        },
      ],
      issues: [
        {
          key: `${code}:ev:d-2`,
          severity: 'error',
          nodeId: 'ev',
          itemId: 'd-2',
          message,
        },
      ],
    });

    expect(select(LABEL).getAttribute('aria-invalid')).not.toBe('true');
    expect(
      screen.getByRole('combobox', {
        name: 'Operação do serviço da mensagem 2',
        description: message,
      }),
    ).toBeTruthy();
  });
});

describe('operação da definição de mensagem reutilizável', () => {
  const initial: Declarations = {
    ...SERVICE_DECLARATIONS,
    eventDefinitions: [
      { id: 'd-1', type: 'message', messageRef: 'm-reserva' },
      { id: 'd-2', type: 'error', errorRef: 'e-estoque' },
    ],
  };

  it('grava a operação e a mantém ao trocar para outra da mesma mensagem', () => {
    const seen = openDefinitionsTab({ initial, tab: 'Mensagens' });

    change('Operação do serviço', 'o-reservar');

    expect(seen.current.eventDefinitions[0]).toEqual({
      id: 'd-1',
      type: 'message',
      messageRef: 'm-reserva',
      operationRef: 'o-reservar',
    });

    change('Operação do serviço', '');

    expect(seen.current.eventDefinitions[0]).toEqual({
      id: 'd-1',
      type: 'message',
      messageRef: 'm-reserva',
    });
  });

  it('só na mensagem, e sem edição para quem só lê', () => {
    openDefinitionsTab({ initial, tab: 'Mensagens', readOnly: true });
    expect(select('Operação do serviço').disabled).toBe(true);

    fireEvent.click(screen.getByRole('tab', { name: 'Erros' }));
    expect(
      screen.queryByRole('combobox', { name: 'Operação do serviço' }),
    ).toBeNull();
  });
});
