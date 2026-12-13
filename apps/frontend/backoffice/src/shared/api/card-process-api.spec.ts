import { apiResponse, clientAnswering } from './api-test-kit';
import { BOARD_ERROR_MESSAGES, boardErrorMessage } from './board-errors';
import { createCardProcessApi } from './card-process-api';

const CARD_BODY = {
  id: 'c-1',
  boardId: 'b-1',
  columnId: 'col-1',
  number: 3,
  code: 'QD-3',
  title: 'Pedido',
  runId: 'run-1',
  startPending: true,
  delegatedTaskId: null,
  revision: 4,
};

describe('createCardProcessApi', () => {
  it('inicia à mão o processo do vínculo e lê a reserva no cartão', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 202, body: CARD_BODY }),
    );

    const result = await createCardProcessApi(client).startCardRun({
      workspaceId: 'w-1',
      cardId: 'c-1',
      bindingKey: 'compras',
      idempotencyKey: 'key-1',
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/w-1/cards/c-1/runs',
      body: { bindingKey: 'compras' },
    });
    expect(sent.headers['idempotency-key']).toBe('key-1');
    expect(result).toMatchObject({
      ok: true,
      value: { runId: 'run-1', startPending: true, delegatedTaskId: null },
    });
  });

  it('delega a etapa e lê o cartão filho com a tarefa', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        status: 201,
        body: {
          ...CARD_BODY,
          id: 'child-1',
          runId: null,
          startPending: false,
          delegatedTaskId: 'run-1.a-1',
        },
      }),
    );

    const result = await createCardProcessApi(client).delegateTask({
      workspaceId: 'w-1',
      cardId: 'c-1',
      taskId: 'run-1.a-1',
      idempotencyKey: 'key-2',
    });

    expect(lastSent()).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/cards/c-1/delegations',
      body: { taskId: 'run-1.a-1' },
    });
    expect(result).toMatchObject({
      ok: true,
      value: { id: 'child-1', runId: null, delegatedTaskId: 'run-1.a-1' },
    });
  });

  it('diz a ação disponível quando o arraste cai numa coluna protegida', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 409,
        body: {
          error: {
            code: 'card_guarded_column',
            message: 'Coluna protegida',
            allowedActions: ['decide_task', 'cancel_run', 'desconhecida'],
          },
        },
      }),
    );

    const result = await createCardProcessApi(client).startCardRun({
      workspaceId: 'w-1',
      cardId: 'c-1',
      bindingKey: 'compras',
      idempotencyKey: 'key-3',
    });

    expect(!result.ok && boardErrorMessage(result.error)).toBe(
      'A coluna é protegida pelo processo vinculado: o cartão só entra nela levado pelo processo. O que dá para fazer: decidir a etapa no painel do cartão; cancelar o processo no painel do cartão.',
    );
  });

  it('tenta de novo a espera vencida e lê o cartão com a espera de volta à fila', async () => {
    const wait = {
      columnId: 'col-2',
      milestone: 'Em análise',
      runId: 'run-1',
      since: '2026-12-12T10:00:00Z',
      deadline: '2026-12-13T10:00:00Z',
      state: 'waiting',
    };
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ status: 200, body: { ...CARD_BODY, capacityWait: wait } }),
    );

    const result = await createCardProcessApi(client).retryCapacityWait({
      workspaceId: 'w-1',
      cardId: 'c-1',
      idempotencyKey: 'key-4',
      revision: 4,
    });

    const sent = lastSent();
    expect(sent).toMatchObject({
      method: 'POST',
      url: '/panel-api/v1/workspaces/w-1/cards/c-1/capacity-retries',
    });
    expect(sent.headers['idempotency-key']).toBe('key-4');
    expect(sent.headers['if-match']).toBe('"4"');
    expect(result).toMatchObject({ ok: true, value: { capacityWait: wait } });
  });

  it('diz que a espera não venceu no 409 capacity_wait_not_expired', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 409,
        body: {
          error: {
            code: 'capacity_wait_not_expired',
            message: 'Sem espera vencida',
          },
        },
      }),
    );

    const result = await createCardProcessApi(client).retryCapacityWait({
      workspaceId: 'w-1',
      cardId: 'c-1',
      idempotencyKey: 'key-5',
    });

    expect(!result.ok && boardErrorMessage(result.error)).toBe(
      BOARD_ERROR_MESSAGES.capacity_wait_not_expired,
    );
  });
});
