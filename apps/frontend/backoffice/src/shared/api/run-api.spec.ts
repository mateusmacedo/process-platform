import { apiResponse, clientAnswering } from './api-test-kit';
import { createRunApi } from './run-api';
import { isRunMissing, runErrorMessage } from './run-errors';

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
