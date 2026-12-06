import { apiResponse, type SentRequest, sentRequest } from './api-test-kit';
import { type BoardApi, createBoardApi } from './board-api';
import { createHttpClient } from './http-client';

const BOARD = {
  id: 'b-1',
  name: 'Compras',
  codePrefix: 'CP',
  rules: ['childInherits', 'outra'],
  doneColumnId: 'c-3',
  labels: [{ id: 'l-1', name: 'Urgente', color: 'danger' }],
  cardCount: 4,
  legacyBindings: null,
  revision: 7,
};

const COLUMN = {
  id: 'c-2',
  name: 'Em andamento',
  wip: { limit: 3, strict: true },
  hidden: false,
  locked: false,
  cardCount: 2,
  revision: 5,
};

function apiAnswering(response: Response) {
  const fetchMock = vi.fn<typeof fetch>(async () => response);
  const api = createBoardApi(
    createHttpClient({ baseUrl: '/panel-api', fetch: fetchMock }),
  );
  return { api, fetchMock };
}

function lastSent(fetchMock: ReturnType<typeof vi.fn<typeof fetch>>) {
  return sentRequest(fetchMock.mock.calls.at(-1) as Parameters<typeof fetch>);
}

const ON_BOARD = { workspaceId: 'w 1', boardId: 'b-1' };
const ON_COLUMN = { ...ON_BOARD, columnId: 'c-2' };
const KEY = { idempotencyKey: 'key-1' };
const BASE = '/panel-api/v1/workspaces/w%201/boards/b-1';

interface CommandCase {
  readonly name: string;
  readonly send: (api: BoardApi) => Promise<unknown>;
  readonly answer: unknown;
  readonly expected: Partial<SentRequest>;
}

const COMMANDS: readonly CommandCase[] = [
  {
    name: 'cria o quadro',
    send: (api) =>
      api.createBoard({ workspaceId: 'w 1', name: 'Compras', ...KEY }),
    answer: BOARD,
    expected: {
      url: '/panel-api/v1/workspaces/w%201/boards',
      method: 'POST',
      body: { name: 'Compras' },
    },
  },
  {
    name: 'muda o nome do quadro com a revisão',
    send: (api) =>
      api.changeBoard({ ...ON_BOARD, name: 'Vendas', revision: 7, ...KEY }),
    answer: BOARD,
    expected: { url: BASE, method: 'PATCH', body: { name: 'Vendas' } },
  },
  {
    name: 'escolhe a coluna de conclusão',
    send: (api) =>
      api.chooseDoneColumn({ ...ON_BOARD, columnId: 'c-3', ...KEY }),
    answer: BOARD,
    expected: {
      url: `${BASE}/done-column`,
      method: 'PUT',
      body: { columnId: 'c-3' },
    },
  },
  {
    name: 'tira a coluna de conclusão',
    send: (api) =>
      api.chooseDoneColumn({ ...ON_BOARD, columnId: null, ...KEY }),
    answer: BOARD,
    expected: { url: `${BASE}/done-column`, method: 'DELETE' },
  },
  {
    name: 'liga uma regra',
    send: (api) =>
      api.chooseRule({
        ...ON_BOARD,
        rule: 'childInherits',
        enabled: true,
        ...KEY,
      }),
    answer: BOARD,
    expected: { url: `${BASE}/rules/childInherits`, method: 'PUT' },
  },
  {
    name: 'desliga uma regra',
    send: (api) =>
      api.chooseRule({
        ...ON_BOARD,
        rule: 'doneWaitsBlockers',
        enabled: false,
        ...KEY,
      }),
    answer: BOARD,
    expected: { url: `${BASE}/rules/doneWaitsBlockers`, method: 'DELETE' },
  },
  {
    name: 'acrescenta a coluna',
    send: (api) => api.addColumn({ ...ON_BOARD, name: 'Revisão', ...KEY }),
    answer: COLUMN,
    expected: {
      url: `${BASE}/columns`,
      method: 'POST',
      body: { name: 'Revisão' },
    },
  },
  {
    name: 'renomeia a coluna',
    send: (api) =>
      api.renameColumn({ ...ON_COLUMN, name: 'Fazendo', revision: 5, ...KEY }),
    answer: COLUMN,
    expected: {
      url: `${BASE}/columns/c-2`,
      method: 'PATCH',
      body: { name: 'Fazendo' },
    },
  },
  {
    name: 'leva a coluna para outra posição',
    send: (api) => api.moveColumn({ ...ON_COLUMN, index: 0, ...KEY }),
    answer: COLUMN,
    expected: {
      url: `${BASE}/columns/c-2/moves`,
      method: 'POST',
      body: { index: 0 },
    },
  },
  {
    name: 'oculta a coluna',
    send: (api) => api.showColumn({ ...ON_COLUMN, hidden: true, ...KEY }),
    answer: COLUMN,
    expected: { url: `${BASE}/columns/c-2/hide`, method: 'POST' },
  },
  {
    name: 'mostra a coluna',
    send: (api) => api.showColumn({ ...ON_COLUMN, hidden: false, ...KEY }),
    answer: COLUMN,
    expected: { url: `${BASE}/columns/c-2/show`, method: 'POST' },
  },
  {
    name: 'trava a coluna',
    send: (api) => api.lockColumn({ ...ON_COLUMN, locked: true, ...KEY }),
    answer: COLUMN,
    expected: { url: `${BASE}/columns/c-2/lock`, method: 'POST' },
  },
  {
    name: 'destrava a coluna',
    send: (api) => api.lockColumn({ ...ON_COLUMN, locked: false, ...KEY }),
    answer: COLUMN,
    expected: { url: `${BASE}/columns/c-2/unlock`, method: 'POST' },
  },
  {
    name: 'põe o limite de cartões',
    send: (api) =>
      api.chooseWipLimit({ ...ON_COLUMN, limit: 3, strict: true, ...KEY }),
    answer: COLUMN,
    expected: {
      url: `${BASE}/columns/c-2/wip-limit`,
      method: 'PUT',
      body: { limit: 3, strict: true },
    },
  },
  {
    name: 'tira o limite de cartões',
    send: (api) =>
      api.chooseWipLimit({ ...ON_COLUMN, limit: null, strict: false, ...KEY }),
    answer: COLUMN,
    expected: { url: `${BASE}/columns/c-2/wip-limit`, method: 'DELETE' },
  },
];

describe('createBoardApi', () => {
  it('lê a lista de quadros do workspace, com o cursor da página seguinte', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ body: { items: [BOARD], nextCursor: 'next' } }),
    );

    const result = await api.listBoards({ workspaceId: 'w-1', cursor: 'abc' });

    expect(result).toEqual({
      ok: true,
      value: {
        items: [{ ...BOARD, rules: ['childInherits'] }],
        nextCursor: 'next',
      },
    });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/boards?cursor=abc',
      method: 'GET',
    });
  });

  it('lê o quadro com as colunas e o catálogo de tipos', async () => {
    const { api } = apiAnswering(
      apiResponse({
        body: {
          ...BOARD,
          columns: [COLUMN, { id: 'c-3', name: 'Concluído', wip: null }],
          cardTypes: [
            { id: 't-1', name: 'Bug', color: 'warning', revision: 2 },
          ],
        },
      }),
    );

    const result = await api.viewBoard({ workspaceId: 'w-1', boardId: 'b-1' });

    expect(result.ok && result.value.columns).toEqual([
      COLUMN,
      {
        id: 'c-3',
        name: 'Concluído',
        wip: null,
        hidden: false,
        locked: false,
        cardCount: 0,
        revision: 0,
      },
    ]);
    expect(result.ok && result.value.cardTypes).toEqual([
      {
        id: 't-1',
        name: 'Bug',
        color: 'warning',
        fields: {},
        cardCount: 0,
        revision: 2,
      },
    ]);
  });

  it('devolve a falha unexpected quando o quadro vem fora do contrato', async () => {
    const { api } = apiAnswering(
      apiResponse({ body: { ...BOARD, columns: [{ name: 'sem id' }] } }),
    );

    const result = await api.viewBoard({ workspaceId: 'w-1', boardId: 'b-1' });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it.each(COMMANDS)('$name com a chave da intenção', async (command) => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ body: command.answer }),
    );

    const result = await command.send(api);

    expect(result).toMatchObject({ ok: true });
    const sent = lastSent(fetchMock);
    expect(sent).toMatchObject(command.expected);
    expect(sent.headers['idempotency-key']).toBe('key-1');
    if (command.expected.body === undefined) {
      expect(sent.body).toBeUndefined();
    }
  });

  it('envia a revisão em If-Match na edição', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ body: COLUMN }));

    await api.renameColumn({ ...ON_COLUMN, name: 'X', revision: 5, ...KEY });

    expect(lastSent(fetchMock).headers['if-match']).toBe('"5"');
  });

  it('exclui o quadro e a coluna, sem corpo na resposta', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ status: 204 }));

    const board = await api.removeBoard({ ...ON_BOARD, revision: 7, ...KEY });
    const column = await api.removeColumn({
      ...ON_COLUMN,
      revision: 5,
      ...KEY,
    });

    expect(board).toEqual({ ok: true, value: undefined });
    expect(column).toEqual({ ok: true, value: undefined });
    const urls = fetchMock.mock.calls.map((call) => sentRequest(call).url);
    expect(urls).toEqual([BASE, `${BASE}/columns/c-2`]);
  });

  it('devolve o erro do serviço com o code e os campos recusados', async () => {
    const { api } = apiAnswering(
      apiResponse({
        status: 400,
        body: {
          error: {
            code: 'invalid_input',
            message: 'Nome inválido.',
            fields: [{ name: 'name', message: 'Obrigatório.' }],
          },
        },
      }),
    );

    const result = await api.addColumn({ ...ON_BOARD, name: '', ...KEY });

    expect(result).toMatchObject({
      ok: false,
      error: {
        kind: 'invalid',
        status: 400,
        problem: {
          type: 'invalid_input',
          fields: [{ name: 'name', message: 'Obrigatório.' }],
        },
      },
    });
  });
});

describe('createBoardApi: catálogos e campo de transição', () => {
  it('entrega junto do quadro as rotas das etiquetas, dos tipos e dos vínculos', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({
        body: { id: 'l-1', name: 'Urgente', color: 'danger', revision: 8 },
      }),
    );

    await api.addLabel({
      ...ON_BOARD,
      name: 'Urgente',
      color: 'danger',
      ...KEY,
    });
    await api.storeLegacyBindings({ ...ON_BOARD, value: null, ...KEY });

    const sent = fetchMock.mock.calls.map((call) => sentRequest(call));
    expect(sent.map((request) => [request.method, request.url])).toEqual([
      ['POST', `${BASE}/labels`],
      ['DELETE', `${BASE}/legacy-bindings`],
    ]);
  });
});
