import { succeeded } from '@/shared/api/api-result';
import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';
import { READINGS_MEMBERS, READINGS_SEED } from './board-readings-test-data';
import { loadedStore } from './command-store-test-kit';

describe('readings.comments', () => {
  it('lê os comentários do mais antigo ao mais recente, com o nome de quem escreveu', async () => {
    const { service, store } = await loadedStore(READINGS_SEED);
    service.seedMembers(READINGS_MEMBERS);

    const read = await store.readings.comments({ cardId: 'k-a' });

    expect(read).toEqual({
      ok: true,
      value: {
        nextCursor: null,
        items: [
          expect.objectContaining({
            id: 'm-1',
            author: 'Ana',
            authorId: 'p-me',
            text: 'Meu',
          }),
          expect.objectContaining({
            id: 'm-2',
            author: 'Bia',
            authorId: 'p-2',
          }),
          expect.objectContaining({
            id: 'm-3',
            author: 'Pessoa fora do espaço',
            authorId: 'p-9',
          }),
        ],
      },
    });
  });

  it('lê os comentários em páginas, com o cursor da seguinte', async () => {
    const { service, store } = await loadedStore(READINGS_SEED);
    service.seedMembers(READINGS_MEMBERS);
    service.setPageSize(2);

    const first = await store.readings.comments({ cardId: 'k-a' });
    const second = await store.readings.comments({
      cardId: 'k-a',
      cursor: first.ok ? (first.value.nextCursor ?? undefined) : undefined,
    });

    expect(first.ok && first.value.items.map((item) => item.id)).toEqual([
      'm-1',
      'm-2',
    ]);
    expect(first.ok && first.value.nextCursor).toBe('2');
    expect(second.ok && second.value.items.map((item) => item.id)).toEqual([
      'm-3',
    ]);
    expect(second.ok && second.value.nextCursor).toBeNull();
  });

  it('devolve o texto da falha da leitura', async () => {
    const { service, store } = await loadedStore(READINGS_SEED);
    service.failNext({ method: 'listComments', failure: { kind: 'network' } });

    const read = await store.readings.comments({ cardId: 'k-a' });

    expect(read).toEqual({
      ok: false,
      message: expect.stringContaining('servidor'),
    });
  });

  it('devolve o texto do code quando o card não existe', async () => {
    const { store } = await loadedStore(READINGS_SEED);

    const read = await store.readings.comments({ cardId: 'k-9' });

    expect(read).toEqual({
      ok: false,
      message: BOARD_ERROR_MESSAGES.not_found,
    });
  });
});

describe('readings.attachments', () => {
  it('lê o arquivo e o link, com o nome de quem anexou', async () => {
    const { service, store } = await loadedStore(READINGS_SEED);
    service.seedMembers(READINGS_MEMBERS);

    const read = await store.readings.attachments('k-a');

    expect(read).toEqual({
      ok: true,
      value: [
        {
          id: 'a-1',
          name: 'plano.txt',
          kind: 'file',
          url: undefined,
          size: 3,
          at: expect.any(String),
          addedBy: 'Ana',
        },
        {
          id: 'a-2',
          name: 'Site',
          kind: 'link',
          url: 'https://exemplo.com',
          size: undefined,
          at: expect.any(String),
          addedBy: 'Ana',
        },
      ],
    });
  });

  it('devolve o texto da falha da leitura', async () => {
    const { service, store } = await loadedStore(READINGS_SEED);
    service.failNext({
      method: 'listAttachments',
      failure: { kind: 'timeout' },
    });

    const read = await store.readings.attachments('k-a');

    expect(read).toEqual({
      ok: false,
      message: expect.stringContaining('demorou demais'),
    });
  });
});

describe('readings.download', () => {
  it('baixa o arquivo do anexo com o nome que o serviço deu', async () => {
    const { store } = await loadedStore(READINGS_SEED);

    const read = await store.readings.download({
      cardId: 'k-a',
      attachmentId: 'a-1',
    });

    expect(read.ok && read.value.fileName).toBe('plano.txt');
    expect(read.ok && read.value.blob.size).toBe(3);
  });

  it('chama o arquivo de "anexo" quando o serviço não deu nome', async () => {
    const { service, store } = await loadedStore(READINGS_SEED);
    vi.spyOn(service.cards, 'downloadAttachment').mockResolvedValueOnce(
      succeeded({ blob: new Blob(['abc']), fileName: null }),
    );

    const read = await store.readings.download({
      cardId: 'k-a',
      attachmentId: 'a-1',
    });

    expect(read.ok && read.value.fileName).toBe('anexo');
  });

  it('não baixa o link, que não é arquivo, e devolve o texto da falha', async () => {
    const { store } = await loadedStore(READINGS_SEED);

    const read = await store.readings.download({
      cardId: 'k-a',
      attachmentId: 'a-2',
    });

    expect(read).toEqual({
      ok: false,
      message: BOARD_ERROR_MESSAGES.not_found,
    });
  });
});
