import { apiResponse, blobText, clientAnswering } from './api-test-kit';
import { ATTACHMENT_MAX_BYTES, createCardExtrasApi } from './card-extras-api';

const ON_CARD = { workspaceId: 'w-1', cardId: 'k-1' };
const COMMAND = { idempotencyKey: 'key-1' };
const CARD_URL = '/panel-api/v1/workspaces/w-1/cards/k-1';

const COMMENT_BODY = {
  id: 'm-1',
  cardId: 'k-1',
  authorId: 'p-1',
  text: 'Ok',
  createdAt: '2026-12-01T10:00:00Z',
};

const FILE_BODY = {
  id: 'a-1',
  cardId: 'k-1',
  name: 'plano.txt',
  kind: 'file',
  mediaType: 'text/plain',
  size: 3,
  url: null,
  addedBy: 'p-1',
  addedAt: '2026-12-01T10:00:00Z',
};

const LINK_BODY = {
  id: 'a-2',
  cardId: 'k-1',
  name: 'Site',
  kind: 'link',
  mediaType: null,
  size: null,
  url: 'https://exemplo.com',
  addedBy: 'p-1',
  addedAt: '2026-12-01T10:05:00Z',
};

function setup(answer: () => Response) {
  const answering = clientAnswering(answer);
  return { ...answering, api: createCardExtrasApi(answering.client) };
}

describe('createCardExtrasApi: comentários', () => {
  it('lê a página dos comentários, com o cursor', async () => {
    const { api, lastSent } = setup(() =>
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
    const { api, lastSent } = setup(() =>
      apiResponse({ body: { items: [], nextCursor: null } }),
    );

    await api.listComments(ON_CARD);

    expect(lastSent().url).toBe(`${CARD_URL}/comments`);
  });

  it('escreve o comentário com a chave da intenção e lê o comentário criado', async () => {
    const { api, lastSent } = setup(() =>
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
    const { api, lastSent } = setup(() => apiResponse({ status: 204 }));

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
    const { api } = setup(() =>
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
    const { api } = setup(() => apiResponse({ status: 201, body: {} }));

    const result = await api.addComment({
      ...ON_CARD,
      ...COMMAND,
      text: 'Ok',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });
});

describe('createCardExtrasApi: anexos', () => {
  it('lê a lista dos anexos, o arquivo e o link', async () => {
    const { api, lastSent } = setup(() =>
      apiResponse({ body: { items: [FILE_BODY, LINK_BODY] } }),
    );

    const result = await api.listAttachments(ON_CARD);

    expect(lastSent()).toMatchObject({
      method: 'GET',
      url: `${CARD_URL}/attachments`,
    });
    expect(result).toEqual({
      ok: true,
      value: [
        {
          id: 'a-1',
          cardId: 'k-1',
          name: 'plano.txt',
          kind: 'file',
          mediaType: 'text/plain',
          size: 3,
          url: null,
          addedBy: 'p-1',
          addedAt: '2026-12-01T10:00:00Z',
        },
        {
          id: 'a-2',
          cardId: 'k-1',
          name: 'Site',
          kind: 'link',
          mediaType: null,
          size: null,
          url: 'https://exemplo.com',
          addedBy: 'p-1',
          addedAt: '2026-12-01T10:05:00Z',
        },
      ],
    });
  });

  it('anexa o arquivo em base64, com o tipo de mídia', async () => {
    const { api, lastSent } = setup(() =>
      apiResponse({ status: 201, body: FILE_BODY }),
    );

    const result = await api.attachFile({
      ...ON_CARD,
      ...COMMAND,
      name: 'plano.txt',
      mediaType: 'text/plain',
      content: 'YWJj',
    });

    expect(lastSent()).toMatchObject({
      method: 'POST',
      url: `${CARD_URL}/attachments`,
      body: { name: 'plano.txt', mediaType: 'text/plain', content: 'YWJj' },
    });
    expect(lastSent().headers['idempotency-key']).toBe('key-1');
    expect(result).toMatchObject({ ok: true, value: { id: 'a-1', size: 3 } });
  });

  it('anexa o link', async () => {
    const { api, lastSent } = setup(() =>
      apiResponse({ status: 201, body: LINK_BODY }),
    );

    const result = await api.attachLink({
      ...ON_CARD,
      ...COMMAND,
      name: 'Site',
      url: 'https://exemplo.com',
    });

    expect(lastSent()).toMatchObject({
      method: 'POST',
      url: `${CARD_URL}/attachments/links`,
      body: { name: 'Site', url: 'https://exemplo.com' },
    });
    expect(result).toMatchObject({
      ok: true,
      value: { id: 'a-2', kind: 'link', url: 'https://exemplo.com' },
    });
  });

  it('devolve o 413 do arquivo grande demais com o code', async () => {
    const { api } = setup(() =>
      apiResponse({
        status: 413,
        body: { error: { code: 'attachment_too_large', message: 'Grande.' } },
      }),
    );

    const result = await api.attachFile({
      ...ON_CARD,
      ...COMMAND,
      name: 'grande.bin',
      content: 'AAAA',
    });

    expect(result).toMatchObject({
      ok: false,
      error: { status: 413, problem: { type: 'attachment_too_large' } },
    });
  });

  it('remove o anexo e aceita a resposta sem corpo', async () => {
    const { api, lastSent } = setup(() => apiResponse({ status: 204 }));

    const result = await api.removeAttachment({
      ...ON_CARD,
      ...COMMAND,
      attachmentId: 'a-1',
    });

    expect(lastSent()).toMatchObject({
      method: 'DELETE',
      url: `${CARD_URL}/attachments/a-1`,
    });
    expect(result).toEqual({ ok: true, value: undefined });
  });

  it('baixa o arquivo do anexo pela rota do conteúdo, com o nome do serviço', async () => {
    const { api, fetchMock } = setup(
      () =>
        new Response('abc', {
          headers: {
            'Content-Disposition': 'attachment; filename="plano.txt"',
          },
        }),
    );

    const result = await api.downloadAttachment({
      ...ON_CARD,
      attachmentId: 'a-1',
    });

    expect(fetchMock.mock.calls[0][0]).toBe(
      `${CARD_URL}/attachments/a-1/content`,
    );
    expect(result.ok && result.value.fileName).toBe('plano.txt');
    expect(result.ok && (await blobText(result.value.blob))).toBe('abc');
  });

  it('devolve a falha do download', async () => {
    const { api } = setup(() => apiResponse({ status: 404 }));

    const result = await api.downloadAttachment({
      ...ON_CARD,
      attachmentId: 'a-1',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'not-found' } });
  });

  it('o teto do arquivo anexado é de 512.000 bytes', () => {
    expect(ATTACHMENT_MAX_BYTES).toBe(512_000);
  });
});

describe('createCardExtrasApi: histórico', () => {
  it('lê a página do histórico, do mais recente ao mais antigo, com o cursor', async () => {
    const { api, lastSent } = setup(() =>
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
    const { api } = setup(() =>
      apiResponse({ body: { items: [{ eventId: 'e-1' }], nextCursor: null } }),
    );

    const result = await api.listActivity(ON_CARD);

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });
});
