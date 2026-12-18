import { describe, expect, it, vi } from 'vitest';

import { type ApiResult, failed, succeeded } from './api-result';
import { createAutomationApi } from './automation-api';
import type { HttpClient, HttpRequest, HttpResponse } from './http-client';

const ON_AUTOMATION = {
  workspaceId: 'w-1',
  boardId: 'b-1',
  automationId: 'aut-1',
};

const EXECUTIONS_PATH =
  '/v1/workspaces/w-1/boards/b-1/automations/aut-1/executions';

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

describe('listExecutions', () => {
  it('pede a primeira página do histórico, sem cursor, e lê os itens e o cursor seguinte', async () => {
    const { client, sent } = answering({
      body: { items: [], nextCursor: '5' },
    });

    const result =
      await createAutomationApi(client).listExecutions(ON_AUTOMATION);

    expect(sent[0]).toMatchObject({ method: 'GET', path: EXECUTIONS_PATH });
    expect(result).toEqual(succeeded({ items: [], nextCursor: '5' }));
  });

  it('manda o cursor da página seguinte na consulta', async () => {
    const { client, sent } = answering({
      body: { items: [], nextCursor: null },
    });

    await createAutomationApi(client).listExecutions({
      ...ON_AUTOMATION,
      cursor: '5',
    });

    expect(sent[0]?.path).toBe(`${EXECUTIONS_PATH}?cursor=5`);
  });

  it('devolve a falha do board quando a página não vem', async () => {
    const client = {
      request: vi.fn(async () => failed({ kind: 'server', status: 500 })),
      download: vi.fn(),
    } as unknown as HttpClient;

    const result =
      await createAutomationApi(client).listExecutions(ON_AUTOMATION);

    expect(result.ok).toBe(false);
  });
});
