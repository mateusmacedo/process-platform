import { apiResponse } from './api-test-kit';
import {
  CARD_URL,
  COMMAND,
  ON_CARD,
  setupExtras,
} from './card-extras-api-test-kit';

const COMMENT_BODY = {
  id: 'm-1',
  cardId: 'k-1',
  authorId: 'p-1',
  text: 'Ok',
  createdAt: '2026-12-01T10:00:00Z',
};

describe('createCardExtrasApi: comentários', () => {
  it('lê a página dos comentários, com o cursor', async () => {
    const { api, lastSent } = setupExtras(() =>
      apiResponse({ body: { items: [COMMENT_BODY], nextCursor: '20' } }),
    );

    const result = await api.listComments({ ...ON_CARD, cursor: '0' });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: `${CARD_URL}/comments?cursor=0`,
    });
    expect(result).toEqual({
      ok: true,
      value: {
        items: [
          {
            id: 'm-1',
            cardId: 'k-1',
            authorId: 'p-1',
            text: 'Ok',
            createdAt: '2026-12-01T10:00:00Z',
          },
        ],
        nextCursor: '20',
      },
    });
  });

  it('lê a primeira página dos comentários sem o cursor', async () => {
    const { api, lastSent } = setupExtras(() =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );

    await api.listComments(ON_CARD);

    expect(lastSent().url).toBe(`${CARD_URL}/comments`);
  });

  it('escreve o comentário com a chave da intenção e lê o comentário criado', async () => {
    const { api, lastSent } = setupExtras(() =>
      apiResponse({ status: 201, body: COMMENT_BODY }),
    );

    const result = await api.addComment({
      ...ON_CARD,
      ...COMMAND,
      text: 'Ok',
    });

    expect(lastSent()).toMatchObject({
      method: 'POST',
      url: `${CARD_URL}/comments`,
      body: { text: 'Ok' },
    });
    expect(lastSent().headers['idempotency-key']).toBe('key-1');
    expect(result).toMatchObject({ ok: true, value: { id: 'm-1' } });
  });

  it('remove o comentário e aceita a resposta sem corpo', async () => {
    const { api, lastSent } = setupExtras(() => apiResponse({ status: 204 }));

    const result = await api.removeComment({
      ...ON_CARD,
      ...COMMAND,
      commentId: 'm-1',
    });

    expect(lastSent()).toMatchObject({
      method: 'DELETE',
      url: `${CARD_URL}/comments/m-1`,
    });
    expect(result).toEqual({ ok: true, value: undefined });
  });

  it('devolve o 403 de quem não escreveu o comentário', async () => {
    const { api } = setupExtras(() =>
      apiResponse({
        status: 403,
        body: { error: { code: 'forbidden', message: 'Só o autor.' } },
      }),
    );

    const result = await api.removeComment({
      ...ON_CARD,
      ...COMMAND,
      commentId: 'm-1',
    });

    expect(result).toMatchObject({
      ok: false,
      error: { status: 403, problem: { type: 'forbidden' } },
    });
  });

  it('devolve unexpected quando o comentário criado está fora do contrato', async () => {
    const { api } = setupExtras(() => apiResponse({ status: 201, body: {} }));

    const result = await api.addComment({
      ...ON_CARD,
      ...COMMAND,
      text: 'Ok',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });
});

describe('createCardExtrasApi: histórico', () => {
  it('lê a página do histórico, do mais recente ao mais antigo, com o cursor', async () => {
    const { api, lastSent } = setupExtras(() =>
      apiResponse({
        body: {
          items: [
            {
              eventId: 'e-2',
              type: 'card.moved.v1',
              occurredAt: '2026-12-01T11:00:00Z',
              actor: 'p-1',
              correlationId: 'c-2',
              causationId: 'c-1',
              body: { toColumnId: 'c-2' },
            },
            { eventId: 'e-1', type: 'card.created.v1', body: 'solto' },
          ],
          nextCursor: null,
        },
      }),
    );

    const result = await api.listActivity({ ...ON_CARD, cursor: '20' });

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: `${CARD_URL}/activity?cursor=20`,
    });
    expect(result).toEqual({
      ok: true,
      value: {
        items: [
          {
            eventId: 'e-2',
            type: 'card.moved.v1',
            occurredAt: '2026-12-01T11:00:00Z',
            actor: 'p-1',
            correlationId: 'c-2',
            causationId: 'c-1',
            body: { toColumnId: 'c-2' },
          },
          {
            eventId: 'e-1',
            type: 'card.created.v1',
            occurredAt: '',
            actor: '',
            correlationId: '',
            causationId: null,
            body: {},
          },
        ],
        nextCursor: null,
      },
    });
  });

  it('devolve unexpected quando um registro do histórico está fora do contrato', async () => {
    const { api } = setupExtras(() =>
      apiResponse({ body: { items: [{ eventId: 'e-1' }], nextCursor: null } }),
    );

    const result = await api.listActivity(ON_CARD);

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });
});
