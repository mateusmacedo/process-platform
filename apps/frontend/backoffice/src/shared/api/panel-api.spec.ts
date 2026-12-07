import { API_ERROR_MESSAGES } from './api-result';
import { apiResponse, sentRequest } from './api-test-kit';
import { createPanelApi, PANEL_API_TIMEOUT_MS } from './panel-api';

describe('createPanelApi', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it('desligada, não há API', () => {
    expect(createPanelApi({ enabled: false })).toBeNull();
  });

  it('ligada, entrega as definições de processo pelo BFF, na própria origem', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: [] }),
    );
    const api = createPanelApi({ enabled: true, fetch: fetchMock });

    await api?.processDefinitions.list();

    const urls = fetchMock.mock.calls.map((call) => sentRequest(call).url);
    expect(urls).toEqual(['/panel-api/process-definitions']);
  });

  it('ligada, entrega o quadro e os cartões do serviço board pelo BFF, sob o workspace', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );
    const api = createPanelApi({ enabled: true, fetch: fetchMock });

    await api?.board.listBoards({ workspaceId: 'w-1' });
    await api?.cards.listCards({
      workspaceId: 'w-1',
      boardId: 'b-1',
      columnId: 'c-1',
    });

    const urls = fetchMock.mock.calls.map((call) => sentRequest(call).url);
    expect(urls).toEqual([
      '/panel-api/v1/workspaces/w-1/boards',
      '/panel-api/v1/workspaces/w-1/boards/b-1/cards?columnId=c-1',
    ]);
  });

  it('sem tempo limite escolhido, espera mais que os 10 s do BFF antes de desistir', async () => {
    vi.useFakeTimers();
    const api = createPanelApi({
      enabled: true,
      fetch: (_input, init) =>
        new Promise((_resolve, reject) => {
          init?.signal?.addEventListener('abort', () => reject(new Error()));
        }),
    });
    let settled = false;

    const pending = api?.board
      .listBoards({ workspaceId: 'w-1' })
      .finally(() => {
        settled = true;
      });
    await vi.advanceTimersByTimeAsync(10_000);
    const settledAtBffDeadline = settled;
    await vi.advanceTimersByTimeAsync(PANEL_API_TIMEOUT_MS - 10_000);

    expect(settledAtBffDeadline).toBe(false);
    expect(PANEL_API_TIMEOUT_MS).toBeGreaterThan(10_000);
    expect(await pending).toMatchObject({
      ok: false,
      error: { kind: 'timeout' },
    });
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

    const pending = api?.processDefinitions.list();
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

    const boards = await api?.board.listBoards({ workspaceId: 'w-1' });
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

  it('com a sessão expirada no BFF (401), o download também diz que é preciso entrar de novo', async () => {
    const api = createPanelApi({
      enabled: true,
      fetch: async () =>
        apiResponse({
          status: 401,
          body: { error: { code: 'unauthenticated', message: 'x' } },
        }),
    });

    const result = await api?.cards.downloadAttachment({
      workspaceId: 'w-1',
      cardId: 'k-1',
      attachmentId: 'a-1',
    });

    expect(result).toEqual({
      ok: false,
      error: expect.objectContaining({
        status: 401,
        message: 'Sua sessão expirou. Entre de novo para continuar.',
      }),
    });
  });

  it('baixa o anexo pelo BFF, sob o workspace, e entrega o arquivo', async () => {
    const fetchMock = vi.fn<typeof fetch>(
      async () =>
        new Response('abc', {
          headers: { 'Content-Disposition': 'attachment; filename="a.txt"' },
        }),
    );
    const api = createPanelApi({ enabled: true, fetch: fetchMock });

    const result = await api?.cards.downloadAttachment({
      workspaceId: 'w-1',
      cardId: 'k-1',
      attachmentId: 'a-1',
    });

    expect(sentRequest(fetchMock.mock.calls[0]).url).toBe(
      '/panel-api/v1/workspaces/w-1/cards/k-1/attachments/a-1/content',
    );
    expect(result).toMatchObject({ ok: true, value: { fileName: 'a.txt' } });
  });

  it('mantém o texto de tela dos outros erros', async () => {
    const api = createPanelApi({
      enabled: true,
      fetch: async () => apiResponse({ status: 502 }),
    });

    const result = await api?.board.listBoards({ workspaceId: 'w-1' });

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
    await loaded.CONFIGURED_PANEL_API?.processDefinitions.list();

    expect(sentRequest(fetchMock.mock.calls[0]).url).toBe(
      '/panel-api/process-definitions',
    );
  });
});
