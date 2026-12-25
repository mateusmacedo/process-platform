import {
  activateReporter,
  type ClientEvent,
  type ClientEventReporter,
} from './client-events';
import { createHttpClient } from './http-client';
import { hangingFetch } from './http-client-test-kit';

const BASE_ROUTE = '/panel-api';
const BOARDS = '/v1/workspaces/ws-1/boards';

function answering(response: () => Response): typeof fetch {
  return async () => response();
}

function answerWith(status: number, body: string | null): typeof fetch {
  return answering(
    () => new Response(body, { status, headers: { 'X-Request-Id': 'req-7' } }),
  );
}

async function errorOf(fetchMock: typeof fetch) {
  const client = createHttpClient({ baseUrl: BASE_ROUTE, fetch: fetchMock });
  const result = await client.request({ method: 'GET', path: BOARDS });
  return result.ok ? null : result.error;
}

describe('createHttpClient: código do atendimento', () => {
  it('põe no texto da falha do servidor o id do pedido', async () => {
    expect(await errorOf(answerWith(502, null))).toMatchObject({
      kind: 'server',
      requestId: 'req-7',
      message:
        'O servidor encontrou um problema. Tente de novo em instantes. Código do atendimento: req-7',
    });
  });

  it('põe o id também na resposta que não deu para ler', async () => {
    expect(await errorOf(answerWith(200, '<html>'))).toMatchObject({
      kind: 'unexpected',
      requestId: 'req-7',
      message:
        'O servidor deu uma resposta inesperada. Código do atendimento: req-7',
    });
  });

  it.each([400, 403, 409, 422])(
    'guarda o id da recusa %s sem o pôr no texto',
    async (status) => {
      const error = await errorOf(answerWith(status, null));

      expect(error?.requestId).toBe('req-7');
      expect(error?.message).not.toContain('req-7');
    },
  );

  it('deixa o texto como está quando a resposta não traz o id', async () => {
    const error = await errorOf(
      answering(() => new Response(null, { status: 500 })),
    );

    expect(error).not.toHaveProperty('requestId');
    expect(error?.message).toBe(
      'O servidor encontrou um problema. Tente de novo em instantes.',
    );
  });
});

describe('createHttpClient: relato do pedido sem resposta', () => {
  const reported: ClientEvent[] = [];
  const reporter: ClientEventReporter = {
    report: (event) => reported.push(event),
    screenRoute: () => '/quadro',
    leave: vi.fn(),
    stop: vi.fn(),
  };
  let deactivate: () => void;

  beforeEach(() => {
    reported.length = 0;
    deactivate = activateReporter(reporter);
  });

  afterEach(() => deactivate());

  it.each<[ClientEvent['kind'], string, typeof fetch]>([
    [
      'request_failed',
      'network',
      async () => {
        throw new TypeError('Failed to fetch');
      },
    ],
    ['request_failed', 'timeout', hangingFetch],
  ])('relata %s com o motivo %s', async (kind, reason, fetchMock) => {
    const client = createHttpClient({
      baseUrl: BASE_ROUTE,
      timeoutMs: 5,
      fetch: fetchMock,
    });

    await client.request({ method: 'POST', path: BOARDS, body: {} });

    expect(reported).toEqual([
      {
        kind,
        route: '/quadro',
        method: 'POST',
        apiRoute: '/panel-api/v1/workspaces/{id}/boards',
        reason,
        durationMs: expect.any(Number),
      },
    ]);
  });

  it('não relata o pedido que o servidor respondeu, nem com erro', async () => {
    await errorOf(answerWith(500, null));
    await errorOf(answerWith(200, '{}'));

    expect(reported).toEqual([]);
  });
});
