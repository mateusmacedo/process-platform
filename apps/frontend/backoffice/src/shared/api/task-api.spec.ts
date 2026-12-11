import { failed } from './api-result';
import { apiResponse, clientAnswering } from './api-test-kit';
import { createTaskApi } from './task-api';
import { taskErrorMessage } from './task-errors';

const TASK_BODY = {
  taskId: 'run-1.a-1',
  runId: 'run-1',
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-1',
  processVersion: 2,
  step: 'step-1',
  stepName: 'Escolher fornecedor',
  state: 'open',
  nodeKind: 'timer',
  resolution: 'choose',
  choices: [{ id: 'x-1', name: 'Fornecedor A' }],
  exceptions: [{ id: 'e-1', name: 'Prazo' }],
  fields: [
    {
      id: 'f-1',
      label: 'Fornecedor',
      type: 'choice',
      required: true,
      options: ['A', 'B'],
    },
    { id: 'f-2', label: 'Valor', type: 'number', required: false },
  ],
  initialValues: { 'f-2': '1000' },
  decision: null,
  openedAt: '2026-12-10T09:30:00Z',
};

describe('createTaskApi', () => {
  it('lê uma página das tarefas abertas de um quadro, com o cursor', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [TASK_BODY], nextCursor: 'abc' } }),
    );

    const result = await createTaskApi(client).listTasks({
      workspaceId: 'w-1',
      state: 'open',
      boardId: 'b-1',
      cursor: 'xyz',
    });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/w-1/tasks?state=open&boardId=b-1&cursor=xyz',
    });
    expect(result).toMatchObject({
      ok: true,
      value: {
        nextCursor: 'abc',
        items: [
          {
            taskId: 'run-1.a-1',
            nodeKind: 'timer',
            resolution: 'choose',
            fields: [
              {
                id: 'f-1',
                type: 'choice',
                required: true,
                options: ['A', 'B'],
              },
              { id: 'f-2', type: 'number', required: false },
            ],
            initialValues: { 'f-2': '1000' },
            decision: null,
          },
        ],
      },
    });
  });

  it('lê o workspace inteiro sem filtro na consulta', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );

    await createTaskApi(client).listTasks({ workspaceId: 'w-1' });

    expect(lastSent().url).toBe('/panel-api/v1/workspaces/w-1/tasks');
  });

  it('recusa como inesperada a página com uma tarefa fora do contrato', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({ body: { items: [{ ...TASK_BODY, state: 'perdida' }] } }),
    );

    const result = await createTaskApi(client).listTasks({
      workspaceId: 'w-1',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('decide com POST, a chave da intenção e o taskId inteiro no caminho', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        status: 202,
        body: {
          taskId: 'run-1.a-1',
          state: 'decided',
          delivery: 'pending',
          decision: {
            action: 'choose',
            exits: ['x-1'],
            values: {
              'f-1': 'A',
              'f-2': 10.5,
              'f-3': true,
              'f-4': null,
              'f-5': {},
            },
            note: null,
            exception: null,
            decidedBy: 'person-1',
            decidedAt: '2026-12-10T12:00:00Z',
          },
        },
      }),
    );

    const result = await createTaskApi(client).decideTask({
      workspaceId: 'w-1',
      taskId: 'run-1.a-1',
      idempotencyKey: 'key-1',
      action: 'choose',
      exits: ['x-1'],
      values: { 'f-1': 'A' },
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/w-1/tasks/run-1.a-1/decisions',
      body: { action: 'choose', exits: ['x-1'], values: { 'f-1': 'A' } },
    });
    expect(sent.headers['idempotency-key']).toBe('key-1');
    expect(result).toMatchObject({
      ok: true,
      value: {
        taskId: 'run-1.a-1',
        decision: {
          action: 'choose',
          values: { 'f-1': 'A', 'f-2': 10.5, 'f-3': true, 'f-4': null },
        },
      },
    });
  });
});

describe('taskErrorMessage', () => {
  it('traz o motivo que o serviço deu para a decisão que a etapa não aceita', () => {
    const error = failed({
      kind: 'invalid',
      status: 400,
      problem: {
        type: 'invalid_input',
        title: 'Preencha o campo Valor.',
        status: 400,
      },
    }).error;

    expect(taskErrorMessage(error)).toBe(
      'A etapa não aceitou a decisão. Confira e tente de novo. Preencha o campo Valor.',
    );
  });

  it('usa o texto da tela para o código conhecido e a mensagem padrão para o resto', () => {
    const closed = failed({
      kind: 'unexpected',
      status: 409,
      problem: { type: 'task_closed', title: 'x', status: 409 },
    }).error;
    const unknown = failed({ kind: 'server', status: 500 }).error;
    const expired = failed({ kind: 'unexpected', status: 401 }).error;

    expect(taskErrorMessage(closed)).toBe(
      'Esta tarefa já foi decidida ou fechada. Atualize a lista para ver as abertas.',
    );
    expect(taskErrorMessage(unknown)).toBe(unknown.message);
    expect(taskErrorMessage(expired)).toBe(
      'Sua sessão expirou. Entre de novo para continuar.',
    );
  });
});
