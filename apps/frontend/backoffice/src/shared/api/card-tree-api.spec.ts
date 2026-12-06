import { apiResponse, clientAnswering } from './api-test-kit';
import { type CardTreeApi, createCardTreeApi } from './card-tree-api';

const CARD_BODY = {
  id: 'k-1',
  columnId: 'c-1',
  title: 'Comprar papel',
  parentId: 'k-0',
  archived: { at: '2026-12-01T10:00:00Z', rootId: 'k-1' },
  revision: 6,
};

const ON_CARD = { workspaceId: 'w-1', cardId: 'k-1' };
const COMMAND = { idempotencyKey: 'key-1', revision: 5 };
const CARD_URL = '/panel-api/v1/workspaces/w-1/cards/k-1';

function setup(
  answer: () => Response = () => apiResponse({ body: CARD_BODY }),
) {
  const answering = clientAnswering(answer);
  return { ...answering, api: createCardTreeApi(answering.client) };
}

interface Sent {
  readonly method: string;
  readonly path: string;
  readonly body?: unknown;
}

type Invoke = (api: CardTreeApi) => Promise<unknown>;

const COMMANDS: ReadonlyArray<readonly [string, Invoke, Sent]> = [
  [
    'escolhe o pai',
    (api) => api.chooseParent({ ...ON_CARD, ...COMMAND, parentId: 'k-0' }),
    { method: 'PUT', path: '/parent', body: { parentId: 'k-0' } },
  ],
  [
    'solta o cartão do pai',
    (api) => api.chooseParent({ ...ON_CARD, ...COMMAND, parentId: null }),
    { method: 'DELETE', path: '/parent' },
  ],
  [
    'passa a ser bloqueado por outro cartão',
    (api) =>
      api.chooseBlocker({
        ...ON_CARD,
        ...COMMAND,
        blockerId: 'k-2',
        on: true,
      }),
    { method: 'PUT', path: '/blockers/k-2' },
  ],
  [
    'deixa de ser bloqueado por outro cartão',
    (api) =>
      api.chooseBlocker({
        ...ON_CARD,
        ...COMMAND,
        blockerId: 'k-2',
        on: false,
      }),
    { method: 'DELETE', path: '/blockers/k-2' },
  ],
  [
    'arquiva o cartão',
    (api) => api.archiveCard({ ...ON_CARD, ...COMMAND }),
    { method: 'POST', path: '/archive' },
  ],
  [
    'restaura o cartão',
    (api) => api.restoreCard({ ...ON_CARD, ...COMMAND }),
    { method: 'POST', path: '/restore' },
  ],
  [
    'copia o cartão',
    (api) => api.copyCard({ ...ON_CARD, ...COMMAND }),
    { method: 'POST', path: '/copies' },
  ],
  [
    'relaciona o cartão com o de outro quadro',
    (api) =>
      api.chooseRelation({
        ...ON_CARD,
        ...COMMAND,
        relatedCardId: 'k-9',
        on: true,
      }),
    { method: 'PUT', path: '/relations/k-9' },
  ],
  [
    'desfaz a relação com o cartão de outro quadro',
    (api) =>
      api.chooseRelation({
        ...ON_CARD,
        ...COMMAND,
        relatedCardId: 'k-9',
        on: false,
      }),
    { method: 'DELETE', path: '/relations/k-9' },
  ],
];

describe('createCardTreeApi: comandos', () => {
  it.each(COMMANDS)(
    '%s, com a chave da intenção e a revisão, e lê o cartão da resposta',
    async (_name, invoke, sent) => {
      const { api, lastSent } = setup();

      const result = await invoke(api);

      expect(lastSent()).toMatchObject({
        method: sent.method,
        url: `${CARD_URL}${sent.path}`,
        body: sent.body,
      });
      expect(lastSent().headers).toMatchObject({
        'idempotency-key': 'key-1',
        'if-match': '"5"',
      });
      expect(result).toMatchObject({
        ok: true,
        value: { id: 'k-1', parentId: 'k-0', revision: 6 },
      });
    },
  );

  it.each(COMMANDS)(
    '%s: com o corpo fora do contrato, devolve unexpected',
    async (_name, invoke) => {
      const { api } = setup(() => apiResponse({ body: { id: 'k-1' } }));

      const result = await invoke(api);

      expect(result).toMatchObject({
        ok: false,
        error: { kind: 'unexpected' },
      });
    },
  );

  it('lê o arquivamento do cartão arquivado', async () => {
    const { api } = setup();

    const result = await api.archiveCard({ ...ON_CARD, ...COMMAND });

    expect(result).toMatchObject({
      ok: true,
      value: { archived: { at: '2026-12-01T10:00:00Z', rootId: 'k-1' } },
    });
  });

  it('devolve o 409 do cartão já arquivado com o code', async () => {
    const { api } = setup(() =>
      apiResponse({
        status: 409,
        body: { error: { code: 'conflict', message: 'Já arquivado.' } },
      }),
    );

    const result = await api.archiveCard({ ...ON_CARD, ...COMMAND });

    expect(result).toMatchObject({
      ok: false,
      error: { status: 409, problem: { type: 'conflict' } },
    });
  });
});

describe('createCardTreeApi: leituras', () => {
  it('lê a página do arquivo do quadro, com o cursor', async () => {
    const { api, lastSent } = setup(() =>
      apiResponse({ body: { items: [CARD_BODY], nextCursor: '20' } }),
    );

    const result = await api.listArchive({
      workspaceId: 'w-1',
      boardId: 'b-1',
      cursor: '10',
    });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: '/panel-api/v1/workspaces/w-1/boards/b-1/archive?cursor=10',
    });
    expect(result).toMatchObject({
      ok: true,
      value: { items: [{ id: 'k-1' }], nextCursor: '20' },
    });
  });

  it('lê a primeira página do arquivo sem o cursor', async () => {
    const { api, lastSent } = setup(() =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );

    await api.listArchive({ workspaceId: 'w-1', boardId: 'b-1' });

    expect(lastSent().url).toBe(
      '/panel-api/v1/workspaces/w-1/boards/b-1/archive',
    );
  });

  it('devolve unexpected quando algum cartão do arquivo não é lido', async () => {
    const { api } = setup(() =>
      apiResponse({ body: { items: [{ id: 'k-1' }], nextCursor: null } }),
    );

    const result = await api.listArchive({
      workspaceId: 'w-1',
      boardId: 'b-1',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('lê as relações do cartão com a outra ponta como está agora', async () => {
    const { api, lastSent } = setup(() =>
      apiResponse({
        body: {
          items: [
            {
              cardId: 'k-9',
              code: 'OP-3',
              title: 'Pedido',
              boardId: 'b-2',
              boardName: 'Operação',
              archived: true,
            },
            { cardId: 'k-8' },
          ],
        },
      }),
    );

    const result = await api.listRelations(ON_CARD);

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: `${CARD_URL}/relations`,
    });
    expect(result).toEqual({
      ok: true,
      value: [
        {
          cardId: 'k-9',
          code: 'OP-3',
          title: 'Pedido',
          boardId: 'b-2',
          boardName: 'Operação',
          archived: true,
        },
        {
          cardId: 'k-8',
          code: '',
          title: '',
          boardId: '',
          boardName: '',
          archived: false,
        },
      ],
    });
  });

  it('devolve unexpected quando a lista de relações está fora do contrato', async () => {
    const { api } = setup(() => apiResponse({ body: { items: [{}] } }));

    const result = await api.listRelations(ON_CARD);

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });
});
