import { API_ERROR_MESSAGES } from './api-result';
import { apiResponse, sentRequest } from './api-test-kit';
import { createPanelApi } from './panel-api';

describe('createPanelApi', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it('desligada, não há API', () => {
    expect(createPanelApi({ enabled: false })).toBeNull();
  });

  it('ligada, entrega os quadros e as definições de processo pelo BFF, na própria origem', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: [] }),
    );
    const api = createPanelApi({ enabled: true, fetch: fetchMock });

    await api?.boards.list();
    await api?.processDefinitions.list();

    const urls = fetchMock.mock.calls.map((call) => sentRequest(call).url);
    expect(urls).toEqual([
      '/panel-api/boards',
      '/panel-api/process-definitions',
    ]);
  });

  it('repassa o tempo limite às chamadas', async () => {
    vi.useFakeTimers();
    const api = createPanelApi({
      enabled: true,
      timeoutMs: 500,
      fetch: (_input, init) =>
        new Promise((_resolve, reject) => {
          init?.signal?.addEventListener('abort', () => reject(new Error()));
        }),
    });

    const pending = api?.boards.list();
    await vi.advanceTimersByTimeAsync(500);

    expect(await pending).toMatchObject({
      ok: false,
      error: { kind: 'timeout' },
    });
  });

  it('com a sessão expirada no BFF (401), diz que é preciso entrar de novo', async () => {
    const api = createPanelApi({
      enabled: true,
      fetch: async () =>
        apiResponse({
          status: 401,
          body: { error: { code: 'unauthenticated', message: 'x' } },
        }),
    });

    const boards = await api?.boards.list();
    const definitions = await api?.processDefinitions.list();

    for (const result of [boards, definitions]) {
      expect(result).toEqual({
        ok: false,
        error: expect.objectContaining({
          status: 401,
          message: 'Sua sessão expirou. Entre de novo para continuar.',
        }),
      });
    }
  });

  it('mantém o texto de tela dos outros erros', async () => {
    const api = createPanelApi({
      enabled: true,
      fetch: async () => apiResponse({ status: 502 }),
    });

    const result = await api?.boards.list();

    expect(result).toMatchObject({
      ok: false,
      error: {
        kind: 'server',
        status: 502,
        message: API_ERROR_MESSAGES.server,
      },
    });
  });
});

describe('CONFIGURED_PANEL_API', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
    vi.unstubAllGlobals();
    vi.resetModules();
  });

  it('sem NEXT_PUBLIC_PANEL_API, o painel fica sem API', async () => {
    vi.stubEnv('NEXT_PUBLIC_PANEL_API', '');
    vi.resetModules();

    const loaded = await import('./panel-api');

    expect(loaded.CONFIGURED_PANEL_API).toBeNull();
  });

  it('com NEXT_PUBLIC_PANEL_API=on, chama a API pelo BFF', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: [] }),
    );
    vi.stubGlobal('fetch', fetchMock);
    vi.stubEnv('NEXT_PUBLIC_PANEL_API', 'on');
    vi.resetModules();

    const loaded = await import('./panel-api');
    await loaded.CONFIGURED_PANEL_API?.boards.list();

    expect(sentRequest(fetchMock.mock.calls[0]).url).toBe('/panel-api/boards');
  });
});
