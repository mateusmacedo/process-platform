import { apiResponse, sentRequest } from './api-test-kit';
import {
  createHttpClient,
  etagOfRevision,
  revisionOfEtag,
} from './http-client';
import { BASE_URL } from './http-client-test-kit';

describe('revisionOfEtag', () => {
  it.each([
    ['"3"', 3],
    ['W/"12"', 12],
    [' "7" ', 7],
  ])('lê a revisão de %s', (etag, revision) => {
    expect(revisionOfEtag(etag)).toBe(revision);
  });

  it.each([
    ['sem o cabeçalho', null],
    ['vazio', '""'],
    ['sem aspas', '3'],
    ['que não é número', '"abc"'],
    ['zero', '"0"'],
    ['grande demais para um inteiro', `"${'9'.repeat(30)}"`],
  ])('não lê revisão de um ETag %s', (_caso, etag) => {
    expect(revisionOfEtag(etag)).toBeNull();
  });
});

describe('etagOfRevision', () => {
  it('põe a revisão entre aspas', () => {
    expect(etagOfRevision(4)).toBe('"4"');
  });
});

describe('createHttpClient', () => {
  afterEach(() => {
    vi.useRealTimers();
    vi.unstubAllGlobals();
  });

  it('chama o endereço base com o caminho, pedindo JSON e sem usar resposta guardada', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: [] }),
    );
    const client = createHttpClient({ baseUrl: BASE_URL, fetch: fetchMock });

    await client.request({ method: 'GET', path: '/boards' });

    const [call] = fetchMock.mock.calls;
    expect(sentRequest(call)).toEqual({
      url: 'http://127.0.0.1:4010/boards',
      method: 'GET',
      headers: { accept: 'application/json, application/problem+json' },
      body: undefined,
    });
    expect(call[1]?.cache).toBe('no-store');
  });

  it('envia o corpo como JSON', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: {} }),
    );
    const client = createHttpClient({ baseUrl: BASE_URL, fetch: fetchMock });

    await client.request({
      method: 'POST',
      path: '/boards',
      body: { id: 'board-2', name: 'Vendas' },
    });

    const sent = sentRequest(fetchMock.mock.calls[0]);
    expect(sent.headers['content-type']).toBe('application/json');
    expect(sent.body).toEqual({ id: 'board-2', name: 'Vendas' });
  });

  it('envia em If-Match a revisão lida, entre aspas', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: {} }),
    );
    const client = createHttpClient({ baseUrl: BASE_URL, fetch: fetchMock });

    await client.request({
      method: 'PUT',
      path: '/boards/board-1',
      body: {},
      ifMatch: 3,
    });

    expect(sentRequest(fetchMock.mock.calls[0]).headers['if-match']).toBe(
      '"3"',
    );
  });

  it('envia em Idempotency-Key a chave da intenção, com PATCH', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: {} }),
    );
    const client = createHttpClient({ baseUrl: BASE_URL, fetch: fetchMock });

    await client.request({
      method: 'PATCH',
      path: '/cards/card-1',
      body: { title: 'Novo' },
      idempotencyKey: 'key-1',
    });

    const sent = sentRequest(fetchMock.mock.calls[0]);
    expect(sent.method).toBe('PATCH');
    expect(sent.headers['idempotency-key']).toBe('key-1');
  });

  it('não envia Idempotency-Key numa chamada sem chave', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: {} }),
    );
    const client = createHttpClient({ baseUrl: BASE_URL, fetch: fetchMock });

    await client.request({ method: 'GET', path: '/boards/board-1' });

    expect(sentRequest(fetchMock.mock.calls[0]).headers).not.toHaveProperty(
      'idempotency-key',
    );
  });

  it('envia em If-Match o id da revisão, entre aspas, quando o ETag do recurso é um id', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: {} }),
    );
    const client = createHttpClient({ baseUrl: BASE_URL, fetch: fetchMock });

    await client.request({
      method: 'PUT',
      path: '/processes/p-1/draft',
      body: {},
      ifMatch: 'r-7',
    });

    expect(sentRequest(fetchMock.mock.calls[0]).headers['if-match']).toBe(
      '"r-7"',
    );
  });

  it('não envia If-Match numa chamada sem revisão', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: {} }),
    );
    const client = createHttpClient({ baseUrl: BASE_URL, fetch: fetchMock });

    await client.request({ method: 'GET', path: '/boards/board-1' });

    expect(sentRequest(fetchMock.mock.calls[0]).headers).not.toHaveProperty(
      'if-match',
    );
  });

  it('devolve o status, o corpo e a revisão do ETag de uma resposta de sucesso', async () => {
    const body = { id: 'board-1', revision: 3 };
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () => apiResponse({ status: 201, body, revision: 3 }),
    });

    const result = await client.request({ method: 'GET', path: '/boards/x' });

    expect(result).toEqual({
      ok: true,
      value: { status: 201, body, revision: 3 },
    });
  });

  it('fica sem revisão quando a resposta não traz ETag', async () => {
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () => apiResponse({ body: [] }),
    });

    const result = await client.request({ method: 'GET', path: '/boards' });

    expect(result).toEqual({
      ok: true,
      value: { status: 200, body: [], revision: null },
    });
  });

  it('aceita a resposta de sucesso sem corpo', async () => {
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () => apiResponse({ status: 204 }),
    });

    const result = await client.request({
      method: 'DELETE',
      path: '/boards/board-1',
    });

    expect(result).toEqual({
      ok: true,
      value: { status: 204, body: undefined, revision: null },
    });
  });

  it('trata como inesperada a resposta de sucesso que não é JSON', async () => {
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () => new Response('<html>ok</html>', { status: 200 }),
    });

    const result = await client.request({ method: 'GET', path: '/boards' });

    expect(result).toMatchObject({
      ok: false,
      error: { kind: 'unexpected', status: 200 },
    });
  });
});
