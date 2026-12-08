import { apiResponse } from './api-test-kit';
import { ATTACHMENT_MAX_BYTES } from './card-extras-api';
import {
  CARD_URL,
  COMMAND,
  ON_CARD,
  setupExtras,
} from './card-extras-api-test-kit';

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

describe('createCardExtrasApi: anexos', () => {
  it('lê a lista dos anexos, o arquivo e o link', async () => {
    const { api, lastSent } = setupExtras(() =>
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
    const { api, lastSent } = setupExtras(() =>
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
    const { api, lastSent } = setupExtras(() =>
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
    const { api } = setupExtras(() =>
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
    const { api, lastSent } = setupExtras(() => apiResponse({ status: 204 }));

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
    const { api, fetchMock } = setupExtras(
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
    expect(result.ok && (await result.value.blob.text())).toBe('abc');
  });

  it('devolve a falha do download', async () => {
    const { api } = setupExtras(() => apiResponse({ status: 404 }));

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
