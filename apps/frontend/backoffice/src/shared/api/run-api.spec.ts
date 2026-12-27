import { apiResponse, clientAnswering } from './api-test-kit';
import { createRunApi } from './run-api';
import {
  isRunMissing,
  messageErrorMessage,
  runErrorMessage,
} from './run-errors';

const RUN_BODY = {
  runId: 'run-1',
  cardId: 'c-1',
  boardId: 'b-1',
  processId: 'p-1',
  processVersion: 2,
  processName: 'Compras',
  bindingKey: 'compras',
  bindingVersion: 1,
  milestones: ['Em análise'],
  trigger: 'manual',
  startedBy: 'person-1',
  startedAt: '2026-12-10T09:00:00Z',
  lifecycle: 'active',
  activations: [
    {
      activationId: 'token-1',
      taskId: 'run-1.a-1',
      step: 'sub/aprovar',
      stepName: 'Aprovar',
      waiting: 'person',
      milestone: null,
    },
  ],
  pending: null,
  closing: null,
};

describe('createRunApi', () => {
  it('lê os Inícios que os vínculos do quadro inscreveram', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [] } }),
    );

    const result = await createRunApi(client).listBoardStarts({
      workspaceId: 'w-1',
      boardId: 'b/1',
    });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/w-1/boards/b%2F1/start-subscriptions',
    });
    expect(result).toMatchObject({ ok: true, value: [] });
  });

  it('lê uma página das execuções do workspace pelo ciclo de vida, com o cursor', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [RUN_BODY], nextCursor: 'abc' } }),
    );

    const result = await createRunApi(client).listRuns({
      workspaceId: 'w-1',
      state: 'paused',
      cursor: 'xyz',
    });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/w-1/runs?cursor=xyz&state=paused',
    });
    expect(result).toMatchObject({
      ok: true,
      value: {
        nextCursor: 'abc',
        items: [
          {
            runId: 'run-1',
            trigger: 'manual',
            lifecycle: 'active',
            activations: [{ taskId: 'run-1.a-1', step: 'sub/aprovar' }],
          },
        ],
      },
    });
  });

  it('lê as execuções do cartão e a linha do tempo de uma execução', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );
    const api = createRunApi(client);

    await api.listCardRuns({ workspaceId: 'w-1', cardId: 'c-1' });
    expect(lastSent().url).toBe('/panel-api/v1/workspaces/w-1/cards/c-1/runs');

    await api.listTimeline({ workspaceId: 'w-1', runId: 'run-1', cursor: 'n' });
    expect(lastSent().url).toBe(
      '/panel-api/v1/workspaces/w-1/runs/run-1/timeline?cursor=n',
    );
  });

  it('lê o estado de cada etapa que vem com a execução', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          ...RUN_BODY,
          stepStates: {
            states: { start: 'done', 'sub/aprovar': 'active' },
            takenExits: ['start:out'],
          },
        },
      }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result.ok && result.value.stepStates?.states.get('start')).toBe(
      'done',
    );
    expect(
      result.ok && [...(result.value.stepStates?.takenExits ?? [])],
    ).toEqual(['start:out']);
  });

  it('lê os dados do processo que vêm com a execução', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        body: {
          ...RUN_BODY,
          data: {
            order: {
              values: { valor: 500 },
              exit: null,
              note: null,
              inputs: {},
            },
          },
        },
      }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result.ok && result.value.data?.get('order')?.values).toEqual({
      valor: 500,
    });
  });

  it('lê o item do "para cada" de cada etapa em curso', async () => {
    const item = {
      taskId: 'run-1.a-2',
      step: 'conferir',
      stepName: 'Conferir',
      waiting: 'person',
      milestone: null,
      item: { index: 0, value: 12.5 },
    };
    const { client } = clientAnswering(() =>
      apiResponse({
        body: { ...RUN_BODY, activations: [...RUN_BODY.activations, item] },
      }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    const activations = result.ok ? result.value.activations : [];
    expect(activations[0]?.item).toBeUndefined();
    expect(activations[1]?.item).toEqual({ index: 0, value: 12.5 });
  });

  it('lê a etapa de temporizador sem tarefa, com o vencimento', async () => {
    const timer = {
      taskId: null,
      step: 'esperar',
      stepName: 'Esperar a resposta',
      waiting: 'time',
      milestone: null,
      dueAt: '2026-12-11T09:00:00-03:00',
    };
    const { client } = clientAnswering(() =>
      apiResponse({ body: { ...RUN_BODY, activations: [timer] } }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result).toMatchObject({
      ok: true,
      value: {
        activations: [
          {
            taskId: null,
            waiting: 'time',
            dueAt: '2026-12-11T09:00:00-03:00',
          },
        ],
      },
    });
  });

  it.each(['person', 'milestone', 'time', 'signal', 'incident', 'child'])(
    'lê a etapa que espera %s',
    async (waiting) => {
      const activation = { ...RUN_BODY.activations[0], waiting };
      const { client } = clientAnswering(() =>
        apiResponse({ body: { ...RUN_BODY, activations: [activation] } }),
      );

      const result = await createRunApi(client).viewRun({
        workspaceId: 'w-1',
        runId: 'run-1',
      });

      expect(result).toMatchObject({
        ok: true,
        value: { activations: [{ waiting }] },
      });
    },
  );

  it('lê a ativação e o evento da etapa que espera um sinal, com o prazo do nó', async () => {
    const signal = {
      activationId: 'token-3',
      taskId: null,
      step: 'aguardar',
      stepName: 'Aguardar o pagamento',
      waiting: 'signal',
      milestone: null,
      eventName: 'pagamento-confirmado',
      dueAt: '2026-12-12T09:00:00Z',
    };
    const withoutEvent = {
      ...signal,
      activationId: 'token-4',
      eventName: null,
    };
    const { client } = clientAnswering(() =>
      apiResponse({
        body: { ...RUN_BODY, activations: [signal, withoutEvent] },
      }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    const activations = result.ok ? result.value.activations : [];
    expect(activations[0]).toMatchObject({
      activationId: 'token-3',
      waiting: 'signal',
      eventName: 'pagamento-confirmado',
      dueAt: '2026-12-12T09:00:00Z',
    });
    expect(activations[1]?.activationId).toBe('token-4');
    expect(activations[1]?.eventName).toBeUndefined();
  });

  it('lê como vazio o identificador da ativação que o serviço não enviou', async () => {
    const withoutId = { ...RUN_BODY.activations[0], activationId: undefined };
    const { client } = clientAnswering(() =>
      apiResponse({ body: { ...RUN_BODY, activations: [withoutId] } }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result).toMatchObject({
      ok: true,
      value: { activations: [{ activationId: '' }] },
    });
  });

  it('lê o vencimento e a tarefa nulos das esperas de pessoa e de marco', async () => {
    const person = { ...RUN_BODY.activations[0], dueAt: null };
    const milestone = {
      taskId: null,
      step: 'marco',
      stepName: 'Em análise',
      waiting: 'milestone',
      milestone: 'Em análise',
      dueAt: null,
    };
    const { client } = clientAnswering(() =>
      apiResponse({
        body: { ...RUN_BODY, activations: [person, milestone] },
      }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result).toMatchObject({
      ok: true,
      value: {
        activations: [
          { waiting: 'person', taskId: 'run-1.a-1' },
          { waiting: 'milestone', taskId: null },
        ],
      },
    });
    const activations = result.ok ? result.value.activations : [];
    expect(activations[0]?.dueAt).toBeUndefined();
    expect(activations[1]?.dueAt).toBeUndefined();
  });

  it('lê a etapa sem vencimento e deixa de fora o vencimento ilegível', async () => {
    const withoutDueAt = RUN_BODY.activations[0];
    const unreadable = { ...withoutDueAt, step: 'outra', dueAt: 'amanhã' };
    const { client } = clientAnswering(() =>
      apiResponse({
        body: { ...RUN_BODY, activations: [withoutDueAt, unreadable] },
      }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    const activations = result.ok ? result.value.activations : [];
    expect(activations).toHaveLength(2);
    expect(activations[0]?.dueAt).toBeUndefined();
    expect(activations[1]?.dueAt).toBeUndefined();
  });

  it('recusa a etapa que espera algo fora da lista', async () => {
    const activation = { ...RUN_BODY.activations[0], waiting: 'webhook' };
    const { client } = clientAnswering(() =>
      apiResponse({ body: { ...RUN_BODY, activations: [activation] } }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result.ok).toBe(false);
  });

  it('lê a execução sem o estado de cada etapa nem os dados, como antes deles', async () => {
    const { client } = clientAnswering(() => apiResponse({ body: RUN_BODY }));

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result).toMatchObject({
      ok: true,
      value: { stepStates: null, data: null },
    });
  });

  it('recusa a execução fora do contrato', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({ body: { ...RUN_BODY, lifecycle: 'perdida' } }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result.ok).toBe(false);
  });

  it('diz que a execução ainda não chegou ao serviço no 404', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 404,
        body: {
          error: { code: 'not_found', message: 'Execução não encontrada' },
        },
      }),
    );

    const result = await createRunApi(client).viewRun({
      workspaceId: 'w-1',
      runId: 'run-1',
    });

    expect(result.ok).toBe(false);
    expect(!result.ok && isRunMissing(result.error)).toBe(true);
  });

  it('pede o cancelamento com a chave da intenção e o motivo, e lê a execução como ficou', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        status: 202,
        body: {
          ...RUN_BODY,
          lifecycle: 'cancelling',
          pending: {
            kind: 'cancel',
            requestedBy: 'person-1',
            reason: 'Duplicado',
            requestedAt: '2026-12-10T10:00:00Z',
          },
        },
      }),
    );

    const result = await createRunApi(client).cancelRun({
      workspaceId: 'w-1',
      runId: 'run-1',
      idempotencyKey: 'key-1',
      reason: '  Duplicado ',
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/w-1/runs/run-1/cancellations',
      body: { reason: 'Duplicado' },
    });
    expect(sent.headers['idempotency-key']).toBe('key-1');
    expect(result).toMatchObject({
      ok: true,
      value: { lifecycle: 'cancelling', pending: { kind: 'cancel' } },
    });
  });

  it('pausa e retoma sem motivo', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 202, body: RUN_BODY }),
    );
    const api = createRunApi(client);

    await api.pauseRun({
      workspaceId: 'w-1',
      runId: 'run-1',
      idempotencyKey: 'k',
    });
    expect(lastSent()).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/runs/run-1/pauses',
      body: { reason: null },
    });

    await api.resumeRun({
      workspaceId: 'w-1',
      runId: 'run-1',
      idempotencyKey: 'k',
    });
    expect(lastSent().url).toBe(
      '/panel-api/v1/workspaces/w-1/runs/run-1/resumptions',
    );
  });

  it('registra o sinal com a chave da intenção e lê o recibo', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        status: 202,
        body: {
          activationId: 'token-3',
          eventName: 'pagamento-confirmado',
          receivedAt: '2026-12-10T12:00:00Z',
        },
      }),
    );

    const result = await createRunApi(client).sendSignal({
      workspaceId: 'w-1',
      runId: 'run-1',
      idempotencyKey: 'key-1',
      activationId: 'token-3',
      eventName: 'pagamento-confirmado',
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/w-1/runs/run-1/signals',
      body: { activationId: 'token-3', eventName: 'pagamento-confirmado' },
    });
    expect(sent.headers['idempotency-key']).toBe('key-1');
    expect(result).toEqual({
      ok: true,
      value: {
        activationId: 'token-3',
        eventName: 'pagamento-confirmado',
        receivedAt: '2026-12-10T12:00:00Z',
      },
    });
  });

  it('recusa o recibo do sinal fora do contrato', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({ status: 202, body: { activationId: 'token-3' } }),
    );

    const result = await createRunApi(client).sendSignal({
      workspaceId: 'w-1',
      runId: 'run-1',
      idempotencyKey: 'key-1',
      activationId: 'token-3',
      eventName: 'pagamento-confirmado',
    });

    expect(result.ok).toBe(false);
  });

  it('traduz a recusa do sinal quando a etapa não espera mais o evento', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 409,
        body: { error: { code: 'activation_not_waiting', message: 'x' } },
      }),
    );

    const result = await createRunApi(client).sendSignal({
      workspaceId: 'w-1',
      runId: 'run-1',
      idempotencyKey: 'key-1',
      activationId: 'token-3',
      eventName: 'pagamento-confirmado',
    });

    expect(!result.ok && runErrorMessage(result.error)).toBe(
      'A etapa não espera mais este evento. Atualize a tela para ver a situação atual.',
    );
  });

  it('registra a mensagem com os dados e a chave da intenção e lê o recibo', async () => {
    const receipt = {
      activationId: 'token-4',
      messageName: 'pedido.recebido',
      receivedAt: '2026-12-10T12:00:00Z',
    };
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 202, body: receipt }),
    );

    const result = await createRunApi(client).sendMessage({
      workspaceId: 'w-1',
      runId: 'run/1',
      idempotencyKey: 'key-1',
      activationId: 'token-4',
      messageName: 'pedido.recebido',
      values: { numero: 7 },
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/w-1/runs/run%2F1/messages',
      body: {
        activationId: 'token-4',
        messageName: 'pedido.recebido',
        values: { numero: 7 },
      },
    });
    expect(sent.headers['idempotency-key']).toBe('key-1');
    expect(result).toEqual({ ok: true, value: receipt });
  });

  it.each([
    [
      400,
      'invalid_input',
      'O serviço de execuções recusou os dados da mensagem. Confira os valores e tente de novo.',
    ],
    [403, 'forbidden', 'Você não tem permissão para fazer isso neste espaço.'],
    [
      404,
      'not_found',
      'Esta execução não está no espaço, ou o início dela ainda não chegou.',
    ],
    [
      409,
      'activation_not_waiting',
      'A etapa não espera mais esta mensagem. Atualize a tela para ver a situação atual.',
    ],
    [
      409,
      'run_closed',
      'A execução já foi encerrada ou está em cancelamento: nada mudou.',
    ],
    [
      409,
      'idempotency_key_reused',
      'Esta ação já foi enviada com outros dados. Faça o pedido de novo.',
    ],
    [
      409,
      'migration_in_progress',
      'A execução está sendo migrada para outra versão. Espere a migração terminar e atualize a tela.',
    ],
    [
      409,
      'conflict',
      'Outro pedido mudava esta execução ao mesmo tempo. Atualize a tela e tente de novo.',
    ],
  ])('diz a recusa %i %s da mensagem', async (status, code, text) => {
    const { client } = clientAnswering(() =>
      apiResponse({ status, body: { error: { code, message: 'x' } } }),
    );

    const result = await createRunApi(client).sendMessage({
      workspaceId: 'w-1',
      runId: 'run-1',
      idempotencyKey: 'key-1',
      activationId: 'token-4',
      messageName: 'pedido.recebido',
    });

    expect(!result.ok && messageErrorMessage(result.error)).toBe(text);
  });

  it('traduz as recusas do serviço no texto da tela', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 409,
        body: { error: { code: 'run_not_paused', message: 'x' } },
      }),
    );

    const result = await createRunApi(client).resumeRun({
      workspaceId: 'w-1',
      runId: 'run-1',
      idempotencyKey: 'k',
    });

    expect(!result.ok && runErrorMessage(result.error)).toBe(
      'A execução não está pausada: não há o que retomar.',
    );
  });
});
