import { apiResponse, sentRequest } from './api-test-kit';
import { createBoardApi } from './board-api';
import {
  BASE,
  BOARD,
  COLUMN,
  COMMANDS,
  KEY,
  ON_BOARD,
  ON_COLUMN,
} from './board-api-test-data';
import { createHttpClient } from './http-client';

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
