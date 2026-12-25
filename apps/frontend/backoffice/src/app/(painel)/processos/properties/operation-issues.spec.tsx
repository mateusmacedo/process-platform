import { screen, within } from '@testing-library/react';

import { readyChoices } from '../activity-choices-test-kit';
import { openDefinitionsTab } from '../definitions/definitions-test-kit';
import type { BlockData } from '../model/blocks';
import { SERVICE_DECLARATIONS } from '../model/declarations-test-kit';
import type { IssueSeverity, ProcessIssue } from '../model/issues';
import { block } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

const FIELD = 'Operação do serviço';

interface IssueOfParams {
  readonly code: string;
  readonly message: string;
  readonly severity?: IssueSeverity;
  readonly nodeId?: string;
  readonly itemId?: string;
}

function issueOf(params: IssueOfParams): ProcessIssue {
  const { code, message, severity = 'error', nodeId, itemId } = params;
  const key = [code, nodeId, itemId].filter(Boolean).join(':');
  return { key, message, severity, nodeId, itemId };
}

interface OpenParams {
  readonly type: string;
  readonly data: Partial<BlockData>;
  readonly issue: ProcessIssue;
}

const open = ({ type, data, issue }: OpenParams) =>
  renderBlock({
    graph: {
      nodes: [block({ id: 'n', type, data: { label: 'Reservar', ...data } })],
      edges: [],
    },
    nodeId: 'n',
    issues: [issue],
    choices: readyChoices(),
    declarations: SERVICE_DECLARATIONS,
  });

const CALL = { operationRef: 'o-reservar' };
const MESSAGE = { ...CALL, messageRef: 'm-aviso' };

/** Cada código novo da validação do `process` sobre a operação, com o texto dele e o lugar em que ele aparece. */
describe('problemas da operação no bloco', () => {
  it.each([
    [
      'unknown-operation',
      'automated-task',
      { operationRef: 'o-sumiu' },
      'Reservar: a operação escolhida não existe.',
    ],
    [
      'operation-not-message',
      'receive-task',
      { operationRef: 'http.request.v2' },
      'Reservar: a operação de uma atividade do catálogo não recebe nem lança uma mensagem declarada.',
    ],
    [
      'operation-not-callable',
      'automated-task',
      { operationRef: 'platform.message.m-aviso.v1' },
      'Reservar: a operação da plataforma só envia e recebe mensagens; escolha a de uma interface do processo ou a da atividade.',
    ],
    [
      'operation-activity-mismatch',
      'automated-task',
      { operationRef: 'http.request.v2', activityType: 'email.send.v1' },
      'Reservar: a operação escolhida é a da atividade "http.request.v2", e o bloco executa outra.',
    ],
    [
      'operation-message-mismatch',
      'send-message',
      MESSAGE,
      'Reservar: a mensagem escolhida não é a de entrada da operação.',
    ],
    [
      'operation-message-mismatch',
      'receive-task',
      MESSAGE,
      'Reservar: a mensagem escolhida não é a de entrada nem a de saída da operação.',
    ],
    [
      'operation-message-mismatch',
      'send-message',
      { operationRef: 'email.send.v1', messageRef: 'm-aviso' },
      'Reservar: a operação de uma atividade do catálogo não leva a mensagem declarada; tire a mensagem ou escolha a operação de uma interface do processo.',
    ],
  ])(
    'mostra %s, em %s, na escolha da operação',
    (code, type, data, message) => {
      open({ type, data, issue: issueOf({ code, message, nodeId: 'n' }) });

      expect(
        screen.getByRole('combobox', {
          name: FIELD,
          description: (text) => text.includes(message),
        }),
      ).toBeTruthy();
    },
  );

  it.each<[string, IssueSeverity, string | undefined, string]>([
    [
      'operation-input-type',
      'error',
      'valor',
      'Reservar: o campo "valor" da mensagem de entrada da operação tem outro tipo na atividade.',
    ],
    [
      'operation-output-type',
      'error',
      'valor',
      'Reservar: o campo "valor" da mensagem de saída da operação tem outro tipo na atividade.',
    ],
    [
      'operation-input-uncovered',
      'warning',
      undefined,
      'Reservar: a atividade não tem na entrada os campos da mensagem da operação: valor, motivo.',
    ],
    [
      'operation-output-uncovered',
      'warning',
      undefined,
      'Reservar: a atividade não tem na saída os campos da mensagem da operação: valor.',
    ],
    [
      'operation-error-not-returned',
      'warning',
      undefined,
      'Reservar: a atividade não devolve estes erros da operação: SEM_ESTOQUE.',
    ],
  ])(
    'mostra %s entre os problemas do bloco',
    (code, severity, itemId, message) => {
      open({
        type: 'automated-task',
        data: { ...CALL, activityType: 'http.request.v2' },
        issue: issueOf({ code, message, severity, itemId, nodeId: 'n' }),
      });

      expect(screen.getByText(message)).toBeTruthy();
    },
  );

  it('pede a atividade que chama a operação declarada', () => {
    const message =
      'Reservar: escolha a atividade que chama a operação do serviço.';
    open({
      type: 'send-message',
      data: { ...CALL, messageRef: 'm-pedido' },
      issue: issueOf({ code: 'activity-missing', message, nodeId: 'n' }),
    });

    expect(screen.getByText(message)).toBeTruthy();
    expect(screen.getByRole('combobox', { name: 'Atividade' })).toBeTruthy();
  });
});

describe('problemas da operação na definição reutilizável', () => {
  it.each([
    ['unknown-operation', 'a operação escolhida não existe.'],
    [
      'operation-not-message',
      'a operação de uma atividade do catálogo não recebe nem lança uma mensagem declarada.',
    ],
    [
      'operation-message-mismatch',
      'a mensagem escolhida não é a de entrada nem a de saída da operação.',
    ],
  ])('mostra %s junto da definição', (code, text) => {
    const message = `A definição de evento "d-1": ${text}`;
    openDefinitionsTab({
      tab: 'Mensagens',
      initial: {
        ...SERVICE_DECLARATIONS,
        eventDefinitions: [
          { id: 'd-1', type: 'message', messageRef: 'm-aviso', ...CALL },
        ],
      },
      issues: [issueOf({ code, message, itemId: 'd-1' })],
    });

    const row = screen.getByRole('listitem', {
      name: /^Definição reutilizável 1/,
    });
    expect(within(row).getByText(message)).toBeTruthy();
  });
});
