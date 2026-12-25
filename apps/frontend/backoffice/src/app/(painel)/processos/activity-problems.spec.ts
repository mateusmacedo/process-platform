import type { ActivityChoices } from './activity-choices';
import { HTTP_REQUEST_V1, readyChoices } from './activity-choices-test-kit';
import {
  activityProblems,
  MESSAGE_ONLY,
  MISSING_ACTIVITY,
  MISSING_CONNECTION,
  MISSING_SEND,
  UNKNOWN_ACTIVITY,
  UNKNOWN_CONNECTION,
  WRONG_CONNECTION_TYPE,
} from './activity-problems';
import type { BlockData } from './model/blocks';

const READY = readyChoices();

const CONFIGURED: BlockData = {
  label: 'Registrar',
  activityType: 'http.request.v1',
  connectionId: 'c-erp',
  inputMappings: [
    { id: 'i-1', key: 'method', expression: '"POST"' },
    { id: 'i-2', key: 'path', expression: '"/pedidos"' },
  ],
};

describe('activityProblems', () => {
  it('não aponta nada no bloco com atividade, conexão e entradas obrigatórias', () => {
    const problems = activityProblems({
      kind: 'automated-task',
      data: CONFIGURED,
      choices: READY,
    });

    expect(problems).toEqual({
      activity: HTTP_REQUEST_V1,
      activityProblem: null,
      connectionProblem: null,
      missingInputs: new Set(),
    });
  });

  it('pede a atividade quando o bloco ainda não tem uma', () => {
    const problems = activityProblems({
      kind: 'automated-task',
      data: { label: 'Registrar', connectionId: 'c-erp' },
      choices: READY,
    });

    expect(problems.activityProblem).toBe(MISSING_ACTIVITY);
    expect(problems.connectionProblem).toBeNull();
  });

  it('pede a mensagem ou a atividade no envio que não tem nenhuma', () => {
    const problems = activityProblems({
      kind: 'send-message',
      data: { label: 'Avisar' },
      choices: READY,
    });

    expect(problems.activityProblem).toBe(MISSING_SEND);
  });

  it('aponta a atividade que não está no catálogo', () => {
    const problems = activityProblems({
      kind: 'automated-task',
      data: { ...CONFIGURED, activityType: 'http.request.v9' },
      choices: READY,
    });

    expect(problems.activityProblem).toBe(UNKNOWN_ACTIVITY);
    expect(problems.activity).toBeUndefined();
  });

  it('recusa no envio de mensagem a atividade que não é de mensagem', () => {
    const problems = activityProblems({
      kind: 'send-message',
      data: CONFIGURED,
      choices: READY,
    });

    expect(problems.activityProblem).toBe(MESSAGE_ONLY);
  });

  it.each([
    ['sem conexão', undefined, MISSING_CONNECTION],
    ['com conexão que saiu do espaço', 'c-gone', UNKNOWN_CONNECTION],
    ['com conexão de outro tipo', 'c-mail', WRONG_CONNECTION_TYPE],
  ])('aponta a conexão do bloco %s', (_, connectionId, expected) => {
    const problems = activityProblems({
      kind: 'automated-task',
      data: { ...CONFIGURED, connectionId },
      choices: READY,
    });

    expect(problems.connectionProblem).toBe(expected);
  });

  it('lista os campos obrigatórios da entrada sem expressão, e não os opcionais', () => {
    const problems = activityProblems({
      kind: 'automated-task',
      data: {
        ...CONFIGURED,
        inputMappings: [{ id: 'i-1', key: 'path', expression: '  ' }],
      },
      choices: READY,
    });

    expect(problems.missingInputs).toEqual(new Set(['method', 'path']));
  });

  it('espera as leituras antes de apontar atividade e conexão desconhecidas', () => {
    const loading: ActivityChoices = {
      activities: { kind: 'loading' },
      connections: { kind: 'loading' },
    };
    const waitingConnections: ActivityChoices = {
      ...READY,
      connections: { kind: 'loading' },
    };

    const unread = activityProblems({
      kind: 'automated-task',
      data: CONFIGURED,
      choices: loading,
    });
    const halfRead = activityProblems({
      kind: 'automated-task',
      data: { ...CONFIGURED, connectionId: 'c-gone' },
      choices: waitingConnections,
    });

    expect(unread.activityProblem).toBeNull();
    expect(halfRead.connectionProblem).toBeNull();
  });
});
