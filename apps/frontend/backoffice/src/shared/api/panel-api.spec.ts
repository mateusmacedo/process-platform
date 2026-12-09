import { API_ERROR_MESSAGES } from './api-result';
import { apiResponse, sentRequest } from './api-test-kit';
import {
  CONFIGURED_PANEL_API,
  createPanelApi,
  PANEL_API_TIMEOUT_MS,
} from './panel-api';

describe('createPanelApi', () => {
  afterEach(() => {
    vi.useRealTimers();
  });

  it('entrega os processos do serviço process pelo BFF, sob o workspace', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );
    const api = createPanelApi({ fetch: fetchMock });

    await api.processes.listProcesses({ workspaceId: 'w-1', archived: false });

    const urls = fetchMock.mock.calls.map((call) => sentRequest(call).url);
    expect(urls).toEqual([
      '/panel-api/v1/workspaces/w-1/processes?archived=false',
    ]);
  });

  it('entrega o quadro e os cartões do serviço board pelo BFF, sob o workspace', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );
    const api = createPanelApi({ fetch: fetchMock });

    await api.board.listBoards({ workspaceId: 'w-1' });
    await api.cards.listCards({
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
      fetch: (_input, init) =>
        new Promise((_resolve, reject) => {
          init?.signal?.addEventListener('abort', () => reject(new Error()));
        }),
    });
    let settled = false;

    const pending = api.board.listBoards({ workspaceId: 'w-1' }).finally(() => {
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
      timeoutMs: 500,
      fetch: (_input, init) =>
        new Promise((_resolve, reject) => {
          init?.signal?.addEventListener('abort', () => reject(new Error()));
        }),
    });

    const pending = api.processes.listProcesses({
      workspaceId: 'w-1',
      archived: false,
    });
    await vi.advanceTimersByTimeAsync(500);

    expect(await pending).toMatchObject({
      ok: false,
      error: { kind: 'timeout' },
    });
  });

  it('com a sessão expirada no BFF (401), diz que é preciso entrar de novo', async () => {
    const api = createPanelApi({
      fetch: async () =>
        apiResponse({
          status: 401,
          body: { error: { code: 'unauthenticated', message: 'x' } },
        }),
    });

    const boards = await api.board.listBoards({ workspaceId: 'w-1' });
    const processes = await api.processes.listProcesses({
      workspaceId: 'w-1',
      archived: false,
    });

    for (const result of [boards, processes]) {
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
      fetch: async () =>
        apiResponse({
          status: 401,
          body: { error: { code: 'unauthenticated', message: 'x' } },
        }),
    });

    const result = await api.cards.downloadAttachment({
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
    const api = createPanelApi({ fetch: fetchMock });

    const result = await api.cards.downloadAttachment({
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
      fetch: async () => apiResponse({ status: 502 }),
    });

    const result = await api.board.listBoards({ workspaceId: 'w-1' });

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
    vi.unstubAllGlobals();
  });

  it('chama a API pelo BFF', async () => {
    const fetchMock = vi.fn<typeof fetch>(async () =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );
    vi.stubGlobal('fetch', fetchMock);

    await CONFIGURED_PANEL_API.processes.listProcesses({
      workspaceId: 'w-1',
      archived: false,
    });

    expect(sentRequest(fetchMock.mock.calls[0]).url).toBe(
      '/panel-api/v1/workspaces/w-1/processes?archived=false',
    );
  });
});
