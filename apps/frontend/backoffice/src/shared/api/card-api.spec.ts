import { apiResponse, sentRequest } from './api-test-kit';
import { createCardApi } from './card-api';
import { createHttpClient } from './http-client';

const CARD = {
  id: 'k-1',
  boardId: 'b-1',
  columnId: 'c-1',
  number: 12,
  code: 'CP-12',
  title: 'Comprar papel',
  description: 'A4',
  typeId: null,
  fields: { quantidade: 10 },
  labelIds: ['l-1'],
  dueDate: '2026-12-10',
  dueDone: false,
  checklist: [{ id: 'i-1', text: 'Cotar', done: true }],
  assigneeId: 'p-1',
  attachmentCount: 1,
  parentId: null,
  blockedBy: ['k-2'],
  relatedCardIds: [],
  children: { total: 2, done: 1 },
  archived: null,
  runId: 'r-1',
  startPending: true,
  delegatedTaskId: null,
  capacityWait: null,
  revision: 3,
};

function apiAnswering(response: Response) {
  const fetchMock = vi.fn<typeof fetch>(async () => response);
  const api = createCardApi(
    createHttpClient({ baseUrl: '/panel-api', fetch: fetchMock }),
  );
  return { api, fetchMock };
}

function lastSent(fetchMock: ReturnType<typeof vi.fn<typeof fetch>>) {
  return sentRequest(fetchMock.mock.calls.at(-1) as Parameters<typeof fetch>);
}

const KEY = { idempotencyKey: 'key-9' };

describe('createCardApi', () => {
  it('lê uma página dos cartões da coluna, com o cursor e a busca', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ body: { items: [CARD], nextCursor: null } }),
    );

    const result = await api.listCards({
      workspaceId: 'w-1',
      boardId: 'b-1',
      columnId: 'c-1',
      cursor: 'abc',
      query: 'papel',
    });

    expect(result).toEqual({
      ok: true,
      value: { items: [CARD], nextCursor: null },
    });
    expect(lastSent(fetchMock).url).toBe(
      '/panel-api/v1/workspaces/w-1/boards/b-1/cards?columnId=c-1&cursor=abc&query=papel',
    );
  });

  it('lê o cartão com os valores que faltam no padrão', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ body: { id: 'k-2', columnId: 'c-1' } }),
    );

    const result = await api.viewCard({ workspaceId: 'w-1', cardId: 'k-2' });

    expect(result.ok && result.value).toMatchObject({
      id: 'k-2',
      title: '',
      typeId: null,
      labelIds: [],
      checklist: [],
      children: { total: 0, done: 0 },
      runId: null,
      startPending: false,
      delegatedTaskId: null,
      revision: 0,
    });
    expect(lastSent(fetchMock)).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/cards/k-2',
      method: 'GET',
    });
  });

  it('devolve a falha unexpected para o cartão sem coluna', async () => {
    const { api } = apiAnswering(apiResponse({ body: { id: 'k-2' } }));

    const result = await api.viewCard({ workspaceId: 'w-1', cardId: 'k-2' });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('cria o cartão no fim da coluna, com a chave da intenção', async () => {
    const { api, fetchMock } = apiAnswering(
      apiResponse({ status: 201, body: CARD }),
    );

    await api.createCard({
      workspaceId: 'w-1',
      boardId: 'b-1',
      columnId: 'c-1',
      title: 'Comprar papel',
      parentId: 'k-0',
      ...KEY,
    });

    const sent = lastSent(fetchMock);
    expect(sent).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/boards/b-1/cards',
      method: 'POST',
      body: { columnId: 'c-1', title: 'Comprar papel', parentId: 'k-0' },
    });
    expect(sent.headers['idempotency-key']).toBe('key-9');
  });

  it('edita o texto do cartão com a revisão em If-Match', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ body: CARD }));

    await api.editCard({
      workspaceId: 'w-1',
      cardId: 'k-1',
      description: null,
      revision: 3,
      ...KEY,
    });

    const sent = lastSent(fetchMock);
    expect(sent).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/cards/k-1',
      method: 'PATCH',
      body: { description: null },
    });
    expect(sent.headers['if-match']).toBe('"3"');
  });

  it('move o cartão para antes de outro, sem If-Match quando não há revisão', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ body: CARD }));

    await api.moveCard({
      workspaceId: 'w-1',
      cardId: 'k-1',
      columnId: 'c-2',
      beforeCardId: 'k-5',
      ...KEY,
    });

    const sent = lastSent(fetchMock);
    expect(sent).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/cards/k-1/moves',
      method: 'POST',
      body: { columnId: 'c-2', beforeCardId: 'k-5' },
    });
    expect(sent.headers).not.toHaveProperty('if-match');
  });

  it('devolve o 409 do limite da coluna com o code', async () => {
    const { api } = apiAnswering(
      apiResponse({
        status: 409,
        body: {
          error: { code: 'column_wip_limit', message: 'Coluna cheia.' },
        },
      }),
    );

    const result = await api.moveCard({
      workspaceId: 'w-1',
      cardId: 'k-1',
      columnId: 'c-2',
      ...KEY,
    });

    expect(result).toMatchObject({
      ok: false,
      error: { status: 409, problem: { type: 'column_wip_limit' } },
    });
  });
});

describe('createCardApi: capacidades do cartão', () => {
  it('entrega junto do cartão os comandos de conteúdo, de posição, os extras e os do processo', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ body: CARD }));
    const on = { workspaceId: 'w-1', cardId: 'k-1', ...KEY };

    await api.chooseDue({ ...on, date: null });
    await api.archiveCard(on);
    await api.startCardRun({ ...on, bindingKey: 'compras' });

    const sent = fetchMock.mock.calls.map((call) => sentRequest(call));
    expect(sent.map((request) => [request.method, request.url])).toEqual([
      ['DELETE', '/panel-api/v1/workspaces/w-1/cards/k-1/due'],
      ['POST', '/panel-api/v1/workspaces/w-1/cards/k-1/archive'],
      ['POST', '/panel-api/v1/workspaces/w-1/cards/k-1/runs'],
    ]);
  });

  it('edita os campos do tipo do cartão e tira o valor de um campo com null', async () => {
    const { api, fetchMock } = apiAnswering(apiResponse({ body: CARD }));

    await api.editCard({
      workspaceId: 'w-1',
      cardId: 'k-1',
      fields: { quantidade: 12, nota: null },
      ...KEY,
    });

    expect(lastSent(fetchMock)).toMatchObject({
      method: 'PATCH',
      body: { fields: { quantidade: 12, nota: null } },
    });
  });
});
