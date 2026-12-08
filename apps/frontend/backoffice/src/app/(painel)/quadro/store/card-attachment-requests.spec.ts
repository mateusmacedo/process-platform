import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';
import { ATTACHMENT_MAX_BYTES } from '@/shared/api/card-extras-api';

import { decodedSize } from './card-extra-requests';
import {
  boardWithTodo,
  cardOnScreen,
  loadedStore,
  methods,
  methodsSince,
} from './command-store-test-kit';

const ATTACHMENT_URL = 'data:text/plain;base64,YWJj';

const PADDING_BY_REMAINDER = ['', 'AA==', 'AAA='];

/** Base64 de `bytes` bytes: 4 caracteres para cada 3 bytes, mais o preenchimento do resto. */
function base64Of(bytes: number): string {
  const groups = Math.floor(bytes / 3);
  return 'A'.repeat(groups * 4) + PADDING_BY_REMAINDER[bytes % 3];
}

describe('decodedSize', () => {
  it.each([
    ['sem preenchimento', 'YWJj', 3],
    ['com um sinal de preenchimento', 'YWI=', 2],
    ['com dois sinais de preenchimento', 'YQ==', 1],
    ['vazio', '', 0],
  ])('conta os bytes do base64 %s', (_caso, base64, bytes) => {
    expect(decodedSize(base64)).toBe(bytes);
  });
});

describe('sendCardExtraIntent: anexos', () => {
  it('anexa o link ao card e relê o card para a contagem de anexos', async () => {
    const { service, store } = await loadedStore();
    const attachLink = vi.spyOn(service.cards, 'attachLink');
    const before = service.calls.length;

    const outcome = await store.send({
      kind: 'add-attachment',
      cardId: 'k-a',
      name: 'Site do fornecedor',
      url: 'https://exemplo.com/preco',
    });

    expect(outcome.kind === 'done' && outcome.createdId).toBeTruthy();
    expect(attachLink).toHaveBeenCalledWith(
      expect.objectContaining({
        cardId: 'k-a',
        name: 'Site do fornecedor',
        url: 'https://exemplo.com/preco',
      }),
    );
    expect(methodsSince({ service, after: before })).toEqual([
      'attachLink',
      'viewCard',
    ]);
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })
        ?.attachmentCount,
    ).toBe(1);
  });

  it('anexa o arquivo da data URL em base64, com o tipo de mídia', async () => {
    const { service, store } = await loadedStore();
    const attachFile = vi.spyOn(service.cards, 'attachFile');

    const outcome = await store.send({
      kind: 'add-attachment',
      cardId: 'k-a',
      name: 'plano.txt',
      url: ATTACHMENT_URL,
    });

    expect(outcome.kind).toBe('done');
    expect(attachFile).toHaveBeenCalledWith(
      expect.objectContaining({
        name: 'plano.txt',
        mediaType: 'text/plain',
        content: 'YWJj',
      }),
    );
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })
        ?.attachmentCount,
    ).toBe(1);
  });

  it.each([
    ['sem tipo de mídia', 'data:;base64,YWJj', undefined],
    [
      'com parâmetros depois do tipo',
      'data:text/plain;charset=utf-8;base64,YWJj',
      'text/plain',
    ],
  ])('lê o tipo de mídia da data URL %s', async (_caso, url, mediaType) => {
    const { service, store } = await loadedStore();
    const attachFile = vi.spyOn(service.cards, 'attachFile');

    await store.send({
      kind: 'add-attachment',
      cardId: 'k-a',
      name: 'x.bin',
      url,
    });

    expect(attachFile).toHaveBeenCalledWith(
      expect.objectContaining({ mediaType, content: 'YWJj' }),
    );
  });

  it.each([
    ['sem base64', 'data:text/plain,abc'],
    ['sem a vírgula', 'data:text/plain;base64'],
  ])('recusa a data URL %s, sem chamar o serviço', async (_caso, url) => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    const outcome = await store.send({
      kind: 'add-attachment',
      cardId: 'k-a',
      name: 'x.txt',
      url,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.invalid_input,
    });
    expect(methodsSince({ service, after: before })).toEqual([]);
  });

  it('recusa o arquivo acima de 512.000 bytes com o texto do 413, sem chamar o serviço', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    const outcome = await store.send({
      kind: 'add-attachment',
      cardId: 'k-a',
      name: 'grande.bin',
      url: `data:application/octet-stream;base64,${base64Of(ATTACHMENT_MAX_BYTES + 3)}`,
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.attachment_too_large,
    });
    expect(methodsSince({ service, after: before })).toEqual([]);
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })
        ?.attachmentCount,
    ).toBe(0);
  });

  it.each([
    ['exatamente no teto, com um sinal de preenchimento', ATTACHMENT_MAX_BYTES],
    [
      'um byte abaixo do teto, com dois sinais de preenchimento',
      ATTACHMENT_MAX_BYTES - 1,
    ],
    ['de 3 bytes, sem preenchimento', 3],
  ])('anexa o arquivo %s', async (_caso, bytes) => {
    const { service, store } = await loadedStore();

    const outcome = await store.send({
      kind: 'add-attachment',
      cardId: 'k-a',
      name: 'limite.bin',
      url: `data:application/octet-stream;base64,${base64Of(bytes)}`,
    });

    expect(outcome.kind).toBe('done');
    expect(methods(service)).toContain('attachFile');
  });

  it.each([
    ['um byte acima do teto, sem preenchimento', ATTACHMENT_MAX_BYTES + 1],
    [
      'dois bytes acima do teto, com dois sinais de preenchimento',
      ATTACHMENT_MAX_BYTES + 2,
    ],
    [
      'três bytes acima do teto, com um sinal de preenchimento',
      ATTACHMENT_MAX_BYTES + 3,
    ],
  ])('recusa o arquivo %s', async (_caso, bytes) => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    const outcome = await store.send({
      kind: 'add-attachment',
      cardId: 'k-a',
      name: 'grande.bin',
      url: `data:application/octet-stream;base64,${base64Of(bytes)}`,
    });

    expect(outcome.kind).toBe('refused');
    expect(methodsSince({ service, after: before })).toEqual([]);
  });

  it('o serviço também recusa o arquivo acima do teto com o 413', async () => {
    const { service } = await loadedStore();

    const result = await service.cards.attachFile({
      workspaceId: 'w-1',
      cardId: 'k-a',
      idempotencyKey: 'k',
      name: 'grande.bin',
      content: base64Of(ATTACHMENT_MAX_BYTES + 3),
    });

    expect(result).toMatchObject({
      ok: false,
      error: { status: 413, problem: { type: 'attachment_too_large' } },
    });
  });

  it('remove o anexo e relê o card para a contagem', async () => {
    const { service, store } = await loadedStore(
      boardWithTodo([
        {
          id: 'k-a',
          title: 'Papel',
          attachments: [{ id: 'a-1', name: 'plano.txt' }],
        },
      ]),
    );
    const before = service.calls.length;

    const outcome = await store.send({
      kind: 'remove-attachment',
      cardId: 'k-a',
      attachmentId: 'a-1',
    });

    expect(outcome).toEqual({ kind: 'done', createdId: undefined });
    expect(methodsSince({ service, after: before })).toEqual([
      'removeAttachment',
      'viewCard',
    ]);
    expect(
      cardOnScreen({ board: store.snapshot().board, cardId: 'k-a' })
        ?.attachmentCount,
    ).toBe(0);
  });

  it('recusa remover o anexo que não existe', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'remove-attachment',
      cardId: 'k-a',
      attachmentId: 'a-9',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
  });
});
