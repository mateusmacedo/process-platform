import { apiResponse, clientAnswering } from './api-test-kit';
import {
  type BoardCatalogApi,
  createBoardCatalogApi,
} from './board-catalog-api';

const ON_BOARD = { workspaceId: 'w-1', boardId: 'b-1' };
const COMMAND = { idempotencyKey: 'key-1', revision: 5 };
const BOARD_URL = '/panel-api/v1/workspaces/w-1/boards/b-1';

const TYPE_BODY = {
  id: 't-1',
  name: 'Pedido',
  color: 'info',
  fields: { type: 'object', properties: {} },
  cardCount: 2,
  revision: 3,
};

const LABEL_BODY = { id: 'l-1', name: 'Urgente', color: 'danger', revision: 7 };

function setup(answer: () => Response) {
  const answering = clientAnswering(answer);
  return { ...answering, api: createBoardCatalogApi(answering.client) };
}

interface Sent {
  readonly method: string;
  readonly path: string;
  readonly body?: unknown;
}

type Invoke = (api: BoardCatalogApi) => Promise<unknown>;

const TYPE_COMMANDS: ReadonlyArray<readonly [string, Invoke, Sent]> = [
  [
    'cria o tipo com os campos',
    (api) =>
      api.addCardType({
        ...ON_BOARD,
        ...COMMAND,
        name: 'Pedido',
        color: 'info',
        fields: { type: 'object' },
      }),
    {
      method: 'POST',
      path: '/card-types',
      body: { name: 'Pedido', color: 'info', fields: { type: 'object' } },
    },
  ],
  [
    'muda o nome e a cor do tipo',
    (api) =>
      api.changeCardType({
        ...ON_BOARD,
        ...COMMAND,
        typeId: 't-1',
        name: 'Pedido novo',
        color: 'success',
      }),
    {
      method: 'PATCH',
      path: '/card-types/t-1',
      body: { name: 'Pedido novo', color: 'success' },
    },
  ],
  [
    'define os campos do tipo',
    (api) =>
      api.defineCardTypeFields({
        ...ON_BOARD,
        ...COMMAND,
        typeId: 't/1',
        fields: { type: 'object', required: ['valor'] },
      }),
    {
      method: 'PUT',
      path: '/card-types/t%2F1/fields',
      body: { type: 'object', required: ['valor'] },
    },
  ],
];

describe('createBoardCatalogApi: tipos de cartão', () => {
  it.each(TYPE_COMMANDS)(
    '%s, com a chave da intenção e a revisão, e lê o tipo da resposta',
    async (_name, invoke, sent) => {
      const { api, lastSent } = setup(() => apiResponse({ body: TYPE_BODY }));

      const result = await invoke(api);

      expect(lastSent()).toMatchObject({
        method: sent.method,
        url: `${BOARD_URL}${sent.path}`,
        body: sent.body,
      });
      expect(lastSent().headers).toMatchObject({
        'idempotency-key': 'key-1',
        'if-match': '"5"',
      });
      expect(result).toEqual({
        ok: true,
        value: {
          id: 't-1',
          name: 'Pedido',
          color: 'info',
          fields: { type: 'object', properties: {} },
          cardCount: 2,
          revision: 3,
        },
      });
    },
  );

  it.each(TYPE_COMMANDS)(
    '%s: com o corpo fora do contrato, devolve unexpected',
    async (_name, invoke) => {
      const { api } = setup(() => apiResponse({ body: { name: 'sem id' } }));

      const result = await invoke(api);

      expect(result).toMatchObject({
        ok: false,
        error: { kind: 'unexpected' },
      });
    },
  );

  it('remove o tipo e aceita a resposta sem corpo', async () => {
    const { api, lastSent } = setup(() => apiResponse({ status: 204 }));

    const result = await api.removeCardType({
      ...ON_BOARD,
      ...COMMAND,
      typeId: 't-1',
    });

    expect(lastSent()).toMatchObject({
      method: 'DELETE',
      url: `${BOARD_URL}/card-types/t-1`,
    });
    expect(lastSent().headers['if-match']).toBe('"5"');
    expect(result).toEqual({ ok: true, value: undefined });
  });

  it('devolve o 409 do tipo em uso com o code', async () => {
    const { api } = setup(() =>
      apiResponse({
        status: 409,
        body: { error: { code: 'card_type_in_use', message: 'Em uso.' } },
      }),
    );

    const result = await api.removeCardType({
      ...ON_BOARD,
      ...COMMAND,
      typeId: 't-1',
    });

    expect(result).toMatchObject({
      ok: false,
      error: { status: 409, problem: { type: 'card_type_in_use' } },
    });
  });
});

describe('createBoardCatalogApi: etiquetas', () => {
  it('cria a etiqueta e lê a revisão nova do quadro junto dela', async () => {
    const { api, lastSent } = setup(() =>
      apiResponse({ status: 201, body: LABEL_BODY }),
    );

    const result = await api.addLabel({
      ...ON_BOARD,
      idempotencyKey: 'key-1',
      name: 'Urgente',
      color: 'danger',
    });

    expect(lastSent()).toMatchObject({
      method: 'POST',
      url: `${BOARD_URL}/labels`,
      body: { name: 'Urgente', color: 'danger' },
    });
    expect(result).toEqual({
      ok: true,
      value: { id: 'l-1', name: 'Urgente', color: 'danger', revision: 7 },
    });
  });

  it('muda o nome e a cor da etiqueta com a revisão do quadro', async () => {
    const { api, lastSent } = setup(() => apiResponse({ body: LABEL_BODY }));

    const result = await api.changeLabel({
      ...ON_BOARD,
      ...COMMAND,
      labelId: 'l-1',
      name: 'Urgente',
    });

    expect(lastSent()).toMatchObject({
      method: 'PATCH',
      url: `${BOARD_URL}/labels/l-1`,
      body: { name: 'Urgente' },
    });
    expect(lastSent().headers['if-match']).toBe('"5"');
    expect(result).toMatchObject({ ok: true, value: { revision: 7 } });
  });

  it('devolve unexpected quando a etiqueta vem sem a revisão', async () => {
    const { api } = setup(() =>
      apiResponse({ body: { id: 'l-1', name: 'A', color: 'danger' } }),
    );

    const result = await api.changeLabel({
      ...ON_BOARD,
      ...COMMAND,
      labelId: 'l-1',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('remove a etiqueta e devolve a revisão nova do quadro, lida do ETag', async () => {
    const { api, lastSent } = setup(() =>
      apiResponse({ status: 204, revision: 8 }),
    );

    const result = await api.removeLabel({
      ...ON_BOARD,
      ...COMMAND,
      labelId: 'l-1',
    });

    expect(lastSent()).toMatchObject({
      method: 'DELETE',
      url: `${BOARD_URL}/labels/l-1`,
    });
    expect(lastSent().headers['if-match']).toBe('"5"');
    expect(result).toEqual({ ok: true, value: 8 });
  });

  it('devolve nulo na remoção sem ETag e a falha do 412', async () => {
    const withoutEtag = setup(() => apiResponse({ status: 204 }));
    const stale = setup(() => apiResponse({ status: 412 }));

    const removed = await withoutEtag.api.removeLabel({
      ...ON_BOARD,
      ...COMMAND,
      labelId: 'l-1',
    });
    const refused = await stale.api.removeLabel({
      ...ON_BOARD,
      ...COMMAND,
      labelId: 'l-1',
    });

    expect(removed).toEqual({ ok: true, value: null });
    expect(refused).toMatchObject({
      ok: false,
      error: { kind: 'conflict', status: 412 },
    });
  });
});
