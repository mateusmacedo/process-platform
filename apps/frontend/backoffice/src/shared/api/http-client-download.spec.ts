import { apiResponse, sentRequest } from './api-test-kit';
import { createHttpClient, fileNameOf } from './http-client';
import { BASE_URL, hangingFetch } from './http-client-test-kit';

describe('fileNameOf', () => {
  it.each([
    ['o nome entre aspas', 'attachment; filename="plano.pdf"', 'plano.pdf'],
    ['o nome sem aspas', 'attachment; filename=plano.pdf', 'plano.pdf'],
    [
      'o nome em UTF-8',
      "attachment; filename*=UTF-8''relat%C3%B3rio%20final.pdf",
      'relatório final.pdf',
    ],
    [
      'o nome em UTF-8, antes do nome em ASCII',
      `attachment; filename="relatorio.pdf"; filename*=UTF-8''relat%C3%B3rio.pdf`,
      'relatório.pdf',
    ],
  ])('lê %s', (_caso, disposition, name) => {
    expect(fileNameOf(disposition)).toBe(name);
  });

  it('cai para o nome em ASCII quando o nome em UTF-8 não se decodifica', () => {
    const disposition = `attachment; filename*=UTF-8''relat%E0%A4%A.pdf; filename="relatorio.pdf"`;

    expect(fileNameOf(disposition)).toBe('relatorio.pdf');
  });

  it.each([
    ['sem o cabeçalho', null],
    ['sem o nome nele', 'attachment'],
    ['com o nome vazio', 'attachment; filename=""'],
    [
      'com o nome em UTF-8 que não se decodifica e sem o outro',
      "attachment; filename*=UTF-8''%E0%A4%A",
    ],
  ])('não lê nome %s', (_caso, disposition) => {
    expect(fileNameOf(disposition)).toBeNull();
  });
});

describe('createHttpClient: download', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it('baixa o arquivo pelo GET, pedindo o binário, e lê o nome do cabeçalho', async () => {
    const fetchMock = vi.fn<typeof fetch>(
      async () =>
        new Response('conteúdo do arquivo', {
          status: 200,
          headers: {
            'Content-Type': 'application/octet-stream',
            'Content-Disposition': 'attachment; filename="plano.txt"',
          },
        }),
    );
    const client = createHttpClient({ baseUrl: BASE_URL, fetch: fetchMock });

    const result = await client.download('/files/a-1');

    const [call] = fetchMock.mock.calls;
    expect(sentRequest(call)).toEqual({
      url: 'http://127.0.0.1:4010/files/a-1',
      method: 'GET',
      headers: {
        accept:
          'application/octet-stream, application/problem+json;q=0.9, application/json;q=0.8',
      },
      body: undefined,
    });
    expect(call[1]?.cache).toBe('no-store');
    expect(result.ok && result.value.fileName).toBe('plano.txt');
    expect(result.ok && (await result.value.blob.text())).toBe(
      'conteúdo do arquivo',
    );
  });

  it('devolve o nome nulo quando o servidor não manda o cabeçalho', async () => {
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () => new Response('abc', { status: 200 }),
    });

    const result = await client.download('/files/a-1');

    expect(result).toMatchObject({ ok: true, value: { fileName: null } });
  });

  it('devolve o problema que o servidor descreveu quando a resposta é um erro', async () => {
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () =>
        apiResponse({
          status: 404,
          body: { error: { code: 'not_found', message: 'Sem anexo.' } },
        }),
    });

    const result = await client.download('/files/a-1');

    expect(result).toMatchObject({
      ok: false,
      error: {
        kind: 'not-found',
        status: 404,
        problem: { type: 'not_found', title: 'Sem anexo.' },
      },
    });
  });

  it('devolve só o status quando o corpo do erro não é JSON', async () => {
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () =>
        new Response('<html>Bad Gateway</html>', { status: 502 }),
    });

    const result = await client.download('/files/a-1');

    expect(result).toMatchObject({
      ok: false,
      error: { kind: 'server', status: 502, problem: undefined },
    });
  });

  it('devolve falha de rede quando o fetch rejeita', async () => {
    const client = createHttpClient({
      baseUrl: BASE_URL,
      fetch: async () => {
        throw new TypeError('Failed to fetch');
      },
    });

    const result = await client.download('/files/a-1');

    expect(result).toMatchObject({ ok: false, error: { kind: 'network' } });
  });

  it('aborta o download e devolve tempo esgotado quando o servidor passa do limite', async () => {
    vi.useFakeTimers();
    const client = createHttpClient({
      baseUrl: BASE_URL,
      timeoutMs: 1_000,
      fetch: hangingFetch,
    });

    const pending = client.download('/files/a-1');
    await vi.advanceTimersByTimeAsync(1_000);

    expect(await pending).toMatchObject({
      ok: false,
      error: { kind: 'timeout' },
    });
  });
});
