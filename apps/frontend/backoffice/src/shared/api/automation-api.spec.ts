import { describe, expect, it, vi } from 'vitest';

import { type ApiResult, failed, succeeded } from './api-result';
import { createAutomationApi, withoutNulls } from './automation-api';
import {
  fakeAutomation,
  fakeDefinition,
  fakeRunResult,
  fakeTemplate,
} from './automation-api-fake';
import type { HttpClient, HttpRequest, HttpResponse } from './http-client';

const ON_BOARD = { workspaceId: 'w-1', boardId: 'b-1' };
const ON_AUTOMATION = { ...ON_BOARD, automationId: 'aut-1' };
const BOARD_PATH = '/v1/workspaces/w-1/boards/b-1/automations';

function answering(response: Partial<HttpResponse>): {
  readonly client: HttpClient;
  readonly sent: HttpRequest[];
} {
  const sent: HttpRequest[] = [];
  const request = vi.fn(
    async (call: HttpRequest): Promise<ApiResult<HttpResponse>> => {
      sent.push(call);
      return succeeded({
        status: 200,
        body: undefined,
        revision: null,
        ...response,
      });
    },
  );
  return {
    client: { request, download: vi.fn() } as unknown as HttpClient,
    sent,
  };
}

describe('createAutomationApi', () => {
  it('lista as automações do quadro pelo caminho do board', async () => {
    const body = { items: [fakeAutomation()] };
    const { client, sent } = answering({ body });

    const result = await createAutomationApi(client).listAutomations(ON_BOARD);

    expect(sent[0]).toEqual({ method: 'GET', path: BOARD_PATH });
    expect(result.ok && result.value).toHaveLength(1);
  });

  it('lê os modelos do espaço de trabalho', async () => {
    const { client, sent } = answering({ body: { items: [fakeTemplate()] } });

    const result = await createAutomationApi(client).listTemplates({
      workspaceId: 'w-1',
    });

    expect(sent[0]?.path).toBe('/v1/workspaces/w-1/automation-templates');
    expect(result.ok && result.value[0]?.key).toBe('parentFollowsChildren');
  });

  it('lê uma automação e leva a revisão do ETag junto', async () => {
    const { client, sent } = answering({ body: fakeAutomation(), revision: 4 });

    const result =
      await createAutomationApi(client).getAutomation(ON_AUTOMATION);

    expect(sent[0]).toEqual({ method: 'GET', path: `${BOARD_PATH}/aut-1` });
    expect(result.ok && result.value.revision).toBe(4);
  });

  it('cria com a chave de idempotência e devolve a automação com a revisão', async () => {
    const { client, sent } = answering({
      status: 201,
      body: fakeAutomation(),
      revision: 1,
    });

    const result = await createAutomationApi(client).createAutomation({
      ...ON_BOARD,
      idempotencyKey: 'chave-1',
      definition: fakeDefinition(),
    });

    expect(sent[0]).toMatchObject({
      method: 'POST',
      path: BOARD_PATH,
      idempotencyKey: 'chave-1',
      body: withoutNulls(fakeDefinition()),
    });
    expect(sent[0]?.ifMatch).toBeUndefined();
    expect(result.ok && result.value.revision).toBe(1);
  });

  it('altera com a revisão lida no If-Match e manda a definição inteira', async () => {
    const { client, sent } = answering({ body: fakeAutomation(), revision: 5 });

    const result = await createAutomationApi(client).changeAutomation({
      ...ON_AUTOMATION,
      idempotencyKey: 'chave-2',
      revision: 4,
      definition: fakeDefinition({ enabled: false }),
    });

    expect(sent[0]).toMatchObject({
      method: 'PATCH',
      path: `${BOARD_PATH}/aut-1`,
      ifMatch: 4,
      idempotencyKey: 'chave-2',
      body: withoutNulls(fakeDefinition({ enabled: false })),
    });
    expect(result.ok && result.value.revision).toBe(5);
  });

  it('remove com a revisão e devolve vazio', async () => {
    const { client, sent } = answering({ status: 204 });

    const result = await createAutomationApi(client).removeAutomation({
      ...ON_AUTOMATION,
      idempotencyKey: 'chave-3',
      revision: 5,
    });

    expect(sent[0]).toMatchObject({
      method: 'DELETE',
      path: `${BOARD_PATH}/aut-1`,
      ifMatch: 5,
    });
    expect(result).toEqual(succeeded(undefined));
  });

  it('testa a seco sob a automação gravada e devolve o resultado', async () => {
    const test = {
      type: 'card.moved',
      version: 1,
      card: {
        id: 'c-1',
        column: 'col-1',
        assignee: '',
        parent: '',
        due: '',
        labels: [],
        fields: {},
      },
    };
    const { client, sent } = answering({ body: fakeRunResult(true) });

    const result = await createAutomationApi(client).testAutomation({
      ...ON_AUTOMATION,
      idempotencyKey: 'chave-4',
      test,
    });

    expect(sent[0]).toMatchObject({
      method: 'POST',
      path: `${BOARD_PATH}/aut-1/test-runs`,
      idempotencyKey: 'chave-4',
      body: test,
    });
    expect(result.ok && result.value.wouldRun).toBe(true);
  });

  it('devolve a falha do cliente como veio', async () => {
    const refusal = failed({ kind: 'conflict', status: 412 });
    const client = {
      request: vi.fn(async () => refusal),
      download: vi.fn(),
    } as unknown as HttpClient;

    const result = await createAutomationApi(client).changeAutomation({
      ...ON_AUTOMATION,
      idempotencyKey: 'chave-5',
      revision: 1,
      definition: fakeDefinition(),
    });

    expect(result).toEqual(refusal);
  });

  it('trata um corpo fora do contrato como falha inesperada, com o status', async () => {
    const { client } = answering({ status: 200, body: { nada: true } });

    const result =
      await createAutomationApi(client).getAutomation(ON_AUTOMATION);

    expect(result.ok).toBe(false);
    expect(!result.ok && result.error.kind).toBe('unexpected');
    expect(!result.ok && result.error.status).toBe(200);
  });

  it('trata uma lista fora do contrato como falha inesperada', async () => {
    const { client } = answering({ body: { items: 'x' } });

    const result = await createAutomationApi(client).listAutomations(ON_BOARD);

    expect(!result.ok && result.error.kind).toBe('unexpected');
  });

  it('trata um teste a seco com resposta fora do contrato como falha inesperada', async () => {
    const { client } = answering({ body: { wouldRun: 'sim' } });

    const result = await createAutomationApi(client).testAutomation({
      ...ON_AUTOMATION,
      idempotencyKey: 'chave-6',
      test: {
        type: 'card.moved',
        version: 1,
        card: {
          id: 'c',
          column: 'x',
          assignee: '',
          parent: '',
          due: '',
          labels: [],
          fields: {},
        },
      },
    });

    expect(!result.ok && result.error.kind).toBe('unexpected');
  });
});
