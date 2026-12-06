import { apiResponse, clientAnswering } from './api-test-kit';
import { createBoardLegacyApi, createCardLegacyApi } from './legacy-api';

const COMMAND = { idempotencyKey: 'key-1', revision: 5 };
const CARD_BODY = { id: 'k-1', columnId: 'c-1', revision: 6 };
const BOARD_BODY = { id: 'b-1', name: 'Compras', revision: 4 };

describe('createCardLegacyApi', () => {
  it('grava a execução do processo no campo de transição do cartão', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { ...CARD_BODY, legacyProcess: { runId: 'r-1' } } }),
    );

    const result = await createCardLegacyApi(client).storeCardLegacy({
      workspaceId: 'w-1',
      cardId: 'k-1',
      ...COMMAND,
      field: 'process',
      value: { runId: 'r-1' },
    });

    expect(lastSent()).toMatchObject({
      method: 'PUT',
      url: '/panel-api/v1/workspaces/w-1/cards/k-1/legacy-process',
      body: { runId: 'r-1' },
    });
    expect(lastSent().headers).toMatchObject({
      'idempotency-key': 'key-1',
      'if-match': '"5"',
    });
    expect(result).toMatchObject({
      ok: true,
      value: { id: 'k-1', legacyProcess: { runId: 'r-1' }, revision: 6 },
    });
  });

  it('grava a etapa de outro cartão que este executa', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: CARD_BODY }),
    );

    await createCardLegacyApi(client).storeCardLegacy({
      workspaceId: 'w-1',
      cardId: 'k-1',
      ...COMMAND,
      field: 'stepOf',
      value: { cardId: 'k-0', tokenId: 't-1' },
    });

    expect(lastSent()).toMatchObject({
      method: 'PUT',
      url: '/panel-api/v1/workspaces/w-1/cards/k-1/legacy-step-of',
      body: { cardId: 'k-0', tokenId: 't-1' },
    });
  });

  it.each([
    ['process', 'legacy-process'],
    ['stepOf', 'legacy-step-of'],
  ] as const)(
    'tira o campo %s com o DELETE, sem corpo',
    async (field, route) => {
      const { client, lastSent } = clientAnswering(() =>
        apiResponse({ body: CARD_BODY }),
      );

      await createCardLegacyApi(client).storeCardLegacy({
        workspaceId: 'w-1',
        cardId: 'k-1',
        ...COMMAND,
        field,
        value: null,
      });

      expect(lastSent()).toMatchObject({
        method: 'DELETE',
        url: `/panel-api/v1/workspaces/w-1/cards/k-1/${route}`,
        body: undefined,
      });
    },
  );

  it('devolve unexpected quando o cartão da resposta está fora do contrato', async () => {
    const { client } = clientAnswering(() => apiResponse({ body: {} }));

    const result = await createCardLegacyApi(client).storeCardLegacy({
      workspaceId: 'w-1',
      cardId: 'k-1',
      idempotencyKey: 'key-1',
      field: 'process',
      value: null,
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });

  it('devolve o 413 do campo grande demais com o code', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({
        status: 413,
        body: { error: { code: 'legacy_field_too_large', message: 'Grande.' } },
      }),
    );

    const result = await createCardLegacyApi(client).storeCardLegacy({
      workspaceId: 'w-1',
      cardId: 'k-1',
      idempotencyKey: 'key-1',
      field: 'process',
      value: { runId: 'r-1' },
    });

    expect(result).toMatchObject({
      ok: false,
      error: { status: 413, problem: { type: 'legacy_field_too_large' } },
    });
  });
});

describe('createBoardLegacyApi', () => {
  it('grava os vínculos e os roteiros no campo de transição do quadro', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        body: { ...BOARD_BODY, legacyBindings: { startBindings: [] } },
      }),
    );

    const result = await createBoardLegacyApi(client).storeLegacyBindings({
      workspaceId: 'w-1',
      boardId: 'b-1',
      ...COMMAND,
      value: { startBindings: [], processes: [] },
    });

    expect(lastSent()).toMatchObject({
      method: 'PUT',
      url: '/panel-api/v1/workspaces/w-1/boards/b-1/legacy-bindings',
      body: { startBindings: [], processes: [] },
    });
    expect(lastSent().headers).toMatchObject({
      'idempotency-key': 'key-1',
      'if-match': '"5"',
    });
    expect(result).toMatchObject({
      ok: true,
      value: { id: 'b-1', legacyBindings: { startBindings: [] } },
    });
  });

  it('tira o campo do quadro com o DELETE, sem corpo', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: BOARD_BODY }),
    );

    await createBoardLegacyApi(client).storeLegacyBindings({
      workspaceId: 'w-1',
      boardId: 'b-1',
      ...COMMAND,
      value: null,
    });

    expect(lastSent()).toMatchObject({
      method: 'DELETE',
      url: '/panel-api/v1/workspaces/w-1/boards/b-1/legacy-bindings',
      body: undefined,
    });
  });

  it('devolve unexpected quando o quadro da resposta está fora do contrato', async () => {
    const { client } = clientAnswering(() => apiResponse({ body: {} }));

    const result = await createBoardLegacyApi(client).storeLegacyBindings({
      workspaceId: 'w-1',
      boardId: 'b-1',
      idempotencyKey: 'key-1',
      value: null,
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });
});
