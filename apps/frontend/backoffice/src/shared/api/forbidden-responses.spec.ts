import type { ApiResult } from './api-result';
import {
  onWorkspaceForbidden,
  withForbiddenReport,
} from './forbidden-responses';
import { createHttpClient, type HttpClient } from './http-client';

interface Reply {
  readonly status: number;
}

function clientReplying({ status }: Reply): HttpClient {
  return withForbiddenReport(
    createHttpClient({
      baseUrl: '',
      fetch: async () => new Response('{}', { status }),
    }),
  );
}

let stop: (() => void) | undefined;

function listen() {
  const listener = vi.fn<(segment: string) => void>();
  stop = onWorkspaceForbidden(listener);
  return listener;
}

function statusOf<T>(result: ApiResult<T>): number | undefined {
  return result.ok ? undefined : result.error.status;
}

describe('withForbiddenReport', () => {
  afterEach(() => stop?.());

  it('avisa o 403 de um caminho do espaço, sem mudar o resultado', async () => {
    const listener = listen();

    const result = await clientReplying({ status: 403 }).request({
      method: 'GET',
      path: '/v1/workspaces/w%201/boards?x=1',
    });

    expect(listener.mock.calls).toEqual([['w%201']]);
    expect(statusOf(result)).toBe(403);
  });

  it('avisa também o download recusado', async () => {
    const listener = listen();

    const result = await clientReplying({ status: 403 }).download(
      '/v1/workspaces/w-1/files/f-1',
    );

    expect(listener.mock.calls).toEqual([['w-1']]);
    expect(statusOf(result)).toBe(403);
  });

  it.each([
    [403, '/access/workspaces/w-1'],
    [403, '/v1/client-events'],
    [401, '/v1/workspaces/w-1/boards'],
    [404, '/v1/workspaces/w-1/boards'],
    [200, '/v1/workspaces/w-1/boards'],
  ])('não avisa o %i de %s', async (status, path) => {
    const listener = listen();

    await clientReplying({ status }).request({ method: 'GET', path });

    expect(listener).not.toHaveBeenCalled();
  });

  it('quem parou de ouvir não é avisado', async () => {
    const listener = listen();
    stop?.();

    await clientReplying({ status: 403 }).request({
      method: 'GET',
      path: '/v1/workspaces/w-1/boards',
    });

    expect(listener).not.toHaveBeenCalled();
  });
});
