import type { ApiErrorKind } from './api-result';
import { apiResponse, sentRequest } from './api-test-kit';
import { createHttpClient, DEFAULT_TIMEOUT_MS } from './http-client';
import { BASE_URL, hangingFetch } from './http-client-test-kit';

describe('createHttpClient: falhas e limite de tempo', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it.each<[number, ApiErrorKind, string]>([
    [404, 'not-found', 'Este item não está mais no servidor'],
    [412, 'conflict', 'Este item foi alterado em outro lugar'],
    [400, 'invalid', 'O servidor recusou os dados enviados.'],
    [422, 'invalid', 'O servidor recusou os dados enviados.'],
    [428, 'invalid', 'O servidor recusou os dados enviados.'],
    [500, 'server', 'O servidor encontrou um problema'],
    [503, 'server', 'O servidor encontrou um problema'],
    [401, 'unexpected', 'O servidor deu uma resposta inesperada.'],
  ])(
    'devolve o status %i como o erro %s, com o texto de tela',
    async (status, kind, message) => {
      const client = createHttpClient({
        baseUrl: BASE_URL,
        fetch: async () => apiResponse({ status }),
      });

      const result = await client.request({ method: 'GET', path: '/boards/x' });

      expect(result).toMatchObject({ ok: false, error: { kind, status } });
      expect(result.ok ? '' : result.error.message).toContain(message);
    },
  );

  it('lê o problema que veio no corpo do erro', async () => {
    const problem = {
      type: 'https://api.exemplo.test/problemas/revisao',
      title: 'Revisão desatualizada',
      status: 412,
      detail: 'O quadro está na revisão 4.',
    };
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () =>
        apiResponse({
          status: 412,
          body: problem,
          contentType: 'application/problem+json',
        }),
    });

    const result = await client.request({ method: 'PUT', path: '/boards/x' });

    expect(result).toMatchObject({
      ok: false,
      error: { kind: 'conflict', status: 412, problem },
    });
  });

  it('fica sem problema quando o corpo do erro não é JSON', async () => {
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () => new Response('Bad Gateway', { status: 502 }),
    });

    const result = await client.request({ method: 'GET', path: '/boards' });

    expect(result).toMatchObject({
      ok: false,
      error: { kind: 'server', status: 502 },
    });
    expect(result.ok ? null : result.error.problem).toBeUndefined();
  });

  it('devolve a falha do fetch como erro de rede', async () => {
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () => {
        throw new TypeError('Failed to fetch');
      },
    });

    const result = await client.request({ method: 'GET', path: '/boards' });

    expect(result).toEqual({
      ok: false,
      error: {
        kind: 'network',
        message:
          'Não foi possível falar com o servidor. Confira a conexão e tente de novo.',
      },
    });
  });

  it('devolve como erro de rede a resposta que cai no meio da leitura do corpo', async () => {
    const broken = apiResponse({ body: {} });
    vi.spyOn(broken, 'text').mockRejectedValue(new TypeError('terminated'));
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () => broken,
    });

    const result = await client.request({ method: 'GET', path: '/boards' });

    expect(result).toMatchObject({ ok: false, error: { kind: 'network' } });
  });

  it('aborta a chamada e devolve tempo esgotado quando o servidor passa do limite', async () => {
    vi.useFakeTimers();
    const client = createHttpClient({
      baseUrl: BASE_URL,
      timeoutMs: 2_000,
      fetch: hangingFetch,
    });

    const pending = client.request({ method: 'GET', path: '/boards' });
    await vi.advanceTimersByTimeAsync(2_000);

    expect(await pending).toEqual({
      ok: false,
      error: {
        kind: 'timeout',
        message: 'O servidor demorou demais para responder. Tente de novo.',
      },
    });
  });

  it('espera 10 segundos quando nenhum limite é informado', async () => {
    vi.useFakeTimers();
    const settled = vi.fn();
    const client = createHttpClient({ baseUrl: BASE_URL, fetch: hangingFetch });

    client.request({ method: 'GET', path: '/boards' }).then(settled);
    await vi.advanceTimersByTimeAsync(DEFAULT_TIMEOUT_MS - 1);
    expect(settled).not.toHaveBeenCalled();
    await vi.advanceTimersByTimeAsync(1);

    expect(DEFAULT_TIMEOUT_MS).toBe(10_000);
    expect(settled).toHaveBeenCalledWith(
      expect.objectContaining({ ok: false }),
    );
  });

  it('desliga o temporizador do limite quando a resposta chega', async () => {
    vi.useFakeTimers();
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () => apiResponse({ body: [] }),
    });

    await client.request({ method: 'GET', path: '/boards' });

    expect(vi.getTimerCount()).toBe(0);
  });

  it('usa o fetch global quando nenhum é informado', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: [] }),
    );
    vi.stubGlobal('fetch', fetchMock);
    const client = createHttpClient({ baseUrl: BASE_URL });

    const result = await client.request({ method: 'GET', path: '/boards' });

    expect(result.ok).toBe(true);
    expect(sentRequest(fetchMock.mock.calls[0]).url).toBe(
      'http://127.0.0.1:4010/boards',
    );
  });
});
