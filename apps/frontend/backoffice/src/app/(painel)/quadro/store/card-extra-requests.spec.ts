import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';
import { ATTACHMENT_MAX_BYTES } from '@/shared/api/card-extras-api';
import { runningCard, runOf } from '../model/process-test-data';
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

describe('sendCardExtraIntent: comentários', () => {
  it('escreve o comentário e devolve o id que o serviço deu', async () => {
    const { service, store } = await loadedStore();
    const before = service.calls.length;

    const outcome = await store.send({
      kind: 'add-comment',
      cardId: 'k-a',
      text: 'Conferir o preço',
    });

    const commentId = outcome.kind === 'done' ? outcome.createdId : undefined;
    expect(commentId).toBeDefined();
    expect(methodsSince(service, before)).toEqual(['addComment']);
    const read = await store.readings.comments({ cardId: 'k-a' });
    expect(read.ok && read.value.items).toMatchObject([
      { id: commentId, text: 'Conferir o preço' },
    ]);
  });

  it('remove o comentário que a própria pessoa escreveu', async () => {
    const { store } = await loadedStore();
    const added = await store.send({
      kind: 'add-comment',
      cardId: 'k-a',
      text: 'Conferir',
    });
    const commentId = added.kind === 'done' ? added.createdId : undefined;

    const outcome = await store.send({
      kind: 'remove-comment',
      cardId: 'k-a',
      commentId: commentId as string,
    });

    const read = await store.readings.comments({ cardId: 'k-a' });
    expect(outcome).toEqual({ kind: 'done', createdId: undefined });
    expect(read.ok && read.value.items).toEqual([]);
  });

  it('recusa remover o comentário de outra pessoa com o texto do 403', async () => {
    const { store } = await loadedStore(
      boardWithTodo([
        {
          id: 'k-a',
          title: 'Papel',
          comments: [{ id: 'm-1', authorId: 'p-2', text: 'De outra pessoa' }],
        },
      ]),
    );

    const outcome = await store.send({
      kind: 'remove-comment',
      cardId: 'k-a',
      commentId: 'm-1',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.forbidden,
    });
  });

  it('recusa remover o comentário que não existe', async () => {
    const { store } = await loadedStore();

    const outcome = await store.send({
      kind: 'remove-comment',
      cardId: 'k-a',
      commentId: 'm-9',
    });

    expect(outcome).toEqual({
      kind: 'refused',
      message: BOARD_ERROR_MESSAGES.not_found,
    });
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
    expect(methodsSince(service, before)).toEqual(['attachLink', 'viewCard']);
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.attachmentCount).toBe(
      1,
    );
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
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.attachmentCount).toBe(
      1,
    );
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
    expect(methodsSince(service, before)).toEqual([]);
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
    expect(methodsSince(service, before)).toEqual([]);
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.attachmentCount).toBe(
      0,
    );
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
    expect(methodsSince(service, before)).toEqual([]);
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
    expect(methodsSince(service, before)).toEqual([
      'removeAttachment',
      'viewCard',
    ]);
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.attachmentCount).toBe(
      0,
    );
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

describe('sendCardExtraIntent: campos de transição', () => {
  it('grava a execução do processo no card e a tira com null', async () => {
    const { service, store } = await loadedStore();
    const run = runOf(runningCard({ id: 'k-a' }));
    const storeCardLegacy = vi.spyOn(service.cards, 'storeCardLegacy');

    await store.send({ kind: 'card-process', cardId: 'k-a', process: run });
    const running = cardOnScreen(store.snapshot().board, 'k-a')?.process;
    await store.send({ kind: 'card-process', cardId: 'k-a', process: null });

    expect(storeCardLegacy.mock.calls[0][0]).toMatchObject({
      field: 'process',
      value: run,
    });
    expect(running).toEqual(run);
    expect(
      cardOnScreen(store.snapshot().board, 'k-a')?.process,
    ).toBeUndefined();
  });

  it('grava a etapa de outro card que este executa e desfaz a ligação com null', async () => {
    const { service, store } = await loadedStore();
    const storeCardLegacy = vi.spyOn(service.cards, 'storeCardLegacy');
    const link = { cardId: 'k-b', tokenId: 'token-1' };

    await store.send({ kind: 'card-step-of', cardId: 'k-a', stepOf: link });
    const linked = cardOnScreen(store.snapshot().board, 'k-a')?.stepOf;
    await store.send({ kind: 'card-step-of', cardId: 'k-a', stepOf: null });

    expect(storeCardLegacy.mock.calls[0][0]).toMatchObject({
      field: 'stepOf',
      value: link,
    });
    expect(linked).toEqual(link);
    expect(cardOnScreen(store.snapshot().board, 'k-a')?.stepOf).toBeUndefined();
  });
});
