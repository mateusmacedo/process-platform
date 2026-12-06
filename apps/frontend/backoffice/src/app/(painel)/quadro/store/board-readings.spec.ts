import { succeeded } from '@/shared/api/api-result';
import { BOARD_ERROR_MESSAGES } from '@/shared/api/board-errors';

import {
  boardWithTodo,
  loadedStore,
  methods,
  OTHER_BOARD_SEED,
  setupStore,
  WORKSPACE_ID,
} from './command-store-test-kit';

const MEMBERS = [
  { personId: 'p-me', name: 'Ana' },
  { personId: 'p-2', name: 'Bia' },
];

const SEED = boardWithTodo([
  {
    id: 'k-a',
    title: 'Papel',
    comments: [
      { id: 'm-1', authorId: 'p-me', text: 'Meu' },
      { id: 'm-2', authorId: 'p-2', text: 'Dela' },
      { id: 'm-3', authorId: 'p-9', text: 'De quem saiu do espaço' },
    ],
    attachments: [
      { id: 'a-1', name: 'plano.txt' },
      { id: 'a-2', name: 'Site', url: 'https://exemplo.com' },
    ],
  },
  { id: 'k-b', title: 'Toner' },
]);

function peopleCalls(service: { calls: readonly { method: string }[] }) {
  return service.calls.filter((call) => call.method === 'workspace').length;
}

describe('readings.comments', () => {
  it('lê os comentários do mais antigo ao mais recente, com o nome de quem escreveu', async () => {
    const { service, store } = await loadedStore(SEED);
    service.seedMembers(MEMBERS);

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
    const { service, store } = await loadedStore(SEED);
    service.seedMembers(MEMBERS);
    service.pageSize = 2;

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
    const { service, store } = await loadedStore(SEED);
    service.failNext('listComments', { kind: 'network' });

    const read = await store.readings.comments({ cardId: 'k-a' });

    expect(read).toEqual({
      ok: false,
      message: expect.stringContaining('servidor'),
    });
  });

  it('devolve o texto do code quando o card não existe', async () => {
    const { store } = await loadedStore(SEED);

    const read = await store.readings.comments({ cardId: 'k-9' });

    expect(read).toEqual({
      ok: false,
      message: BOARD_ERROR_MESSAGES.not_found,
    });
  });
});

describe('readings.attachments', () => {
  it('lê o arquivo e o link, com o nome de quem anexou', async () => {
    const { service, store } = await loadedStore(SEED);
    service.seedMembers(MEMBERS);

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
    const { service, store } = await loadedStore(SEED);
    service.failNext('listAttachments', { kind: 'timeout' });

    const read = await store.readings.attachments('k-a');

    expect(read).toEqual({
      ok: false,
      message: expect.stringContaining('demorou demais'),
    });
  });
});

describe('readings.download', () => {
  it('baixa o arquivo do anexo com o nome que o serviço deu', async () => {
    const { store } = await loadedStore(SEED);

    const read = await store.readings.download({
      cardId: 'k-a',
      attachmentId: 'a-1',
    });

    expect(read.ok && read.value.fileName).toBe('plano.txt');
    expect(read.ok && read.value.blob.size).toBe(3);
  });

  it('chama o arquivo de "anexo" quando o serviço não deu nome', async () => {
    const { service, store } = await loadedStore(SEED);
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
    const { store } = await loadedStore(SEED);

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

describe('readings.activity', () => {
  it('lê o histórico em uma frase, com quem agiu e o nome das colunas e dos tipos', async () => {
    const { service, store } = await loadedStore(SEED);
    service.seedMembers(MEMBERS);
    service.seedActivity('k-a', [
      {
        type: 'card.moved.v1',
        actor: 'p-2',
        body: { fromColumnId: 'todo', toColumnId: 'done' },
      },
      {
        type: 'card.type-changed.v1',
        actor: 'system',
        body: { typeId: 't-order' },
      },
      { type: 'card.misterioso.v1' },
    ]);

    const read = await store.readings.activity({ cardId: 'k-a' });

    expect(read).toEqual({
      ok: true,
      value: {
        nextCursor: null,
        items: [
          {
            id: expect.any(String),
            at: expect.any(String),
            text: 'Movido de A fazer para Concluído.',
            actor: 'Bia',
            byRule: false,
          },
          expect.objectContaining({
            text: 'Tipo alterado para Pedido.',
            actor: 'Regra do quadro',
            byRule: true,
          }),
          expect.objectContaining({
            text: 'Mudança registrada.',
            actor: 'Ana',
            byRule: false,
          }),
        ],
      },
    });
  });

  it('lê o histórico em páginas, com o cursor da seguinte', async () => {
    const { service, store } = await loadedStore(SEED);
    service.seedActivity('k-a', [
      { type: 'card.created.v1', body: { columnId: 'todo' } },
      { type: 'card.description-changed.v1' },
      { type: 'card.due-cleared.v1' },
    ]);
    service.pageSize = 2;

    const first = await store.readings.activity({ cardId: 'k-a' });
    const second = await store.readings.activity({
      cardId: 'k-a',
      cursor: '2',
    });

    expect(first.ok && first.value.items.map((line) => line.text)).toEqual([
      'Criado em A fazer.',
      'Descrição alterada.',
    ]);
    expect(first.ok && first.value.nextCursor).toBe('2');
    expect(second.ok && second.value.items.map((line) => line.text)).toEqual([
      'Prazo retirado.',
    ]);
  });

  it('usa a frase de coluna removida quando o quadro ainda não foi lido', async () => {
    const { service, store } = setupStore(SEED);
    service.seedActivity('k-a', [
      {
        type: 'card.moved.v1',
        body: { fromColumnId: 'todo', toColumnId: 'done' },
      },
    ]);

    const read = await store.readings.activity({ cardId: 'k-a' });

    expect(read.ok && read.value.items[0].text).toBe(
      'Movido de uma coluna removida para uma coluna removida.',
    );
  });

  it('devolve o texto da falha da leitura', async () => {
    const { service, store } = await loadedStore(SEED);
    service.failNext('listActivity', { kind: 'network' });

    const read = await store.readings.activity({ cardId: 'k-a' });

    expect(read.ok).toBe(false);
  });
});

describe('readings.people', () => {
  it('lê as pessoas do espaço uma só vez, para as leituras que dão nome a quem agiu', async () => {
    const { service, store } = await loadedStore(SEED);
    service.seedMembers(MEMBERS);

    const first = await store.readings.people();
    await store.readings.comments({ cardId: 'k-a' });
    await store.readings.attachments('k-a');
    await store.readings.activity({ cardId: 'k-a' });
    const again = await store.readings.people();

    expect(first).toEqual({
      ok: true,
      value: [
        { id: 'p-me', name: 'Ana' },
        { id: 'p-2', name: 'Bia' },
      ],
    });
    expect(again).toEqual(first);
    expect(peopleCalls(service)).toBe(1);
  });

  it('lê de novo depois de uma falha', async () => {
    const { service, store } = await loadedStore(SEED);
    service.seedMembers(MEMBERS);
    service.failNext('workspace', { kind: 'network' });

    const failed = await store.readings.people();
    const retried = await store.readings.people();
    await store.readings.people();

    expect(failed).toEqual({
      ok: false,
      message: expect.stringContaining('servidor'),
    });
    expect(retried.ok).toBe(true);
    expect(peopleCalls(service)).toBe(2);
  });

  it('sem as pessoas, as leituras chamam todo mundo de "Pessoa fora do espaço" e tentam de novo na seguinte', async () => {
    const { service, store } = await loadedStore(SEED);
    service.seedMembers(MEMBERS);
    service.failNext('workspace', { kind: 'network' });

    const without = await store.readings.comments({ cardId: 'k-a' });
    const retried = await store.readings.comments({ cardId: 'k-a' });

    expect(
      without.ok && without.value.items.map((item) => item.author),
    ).toEqual(Array(3).fill('Pessoa fora do espaço'));
    expect(retried.ok && retried.value.items[0].author).toBe('Ana');
    expect(peopleCalls(service)).toBe(2);
  });
});

describe('readings.archive', () => {
  it('lê o arquivo do mais recente ao mais antigo, uma entrada por card escolhido', async () => {
    const { store } = await loadedStore();
    await store.send({ kind: 'archive-card', cardId: 'k-a' });
    await store.send({ kind: 'archive-card', cardId: 'k-b' });

    const read = await store.readings.archive();

    expect(read).toEqual({
      ok: true,
      value: {
        nextCursor: null,
        items: [
          {
            id: 'k-b',
            archivedAt: expect.any(String),
            cards: [
              {
                card: expect.objectContaining({ id: 'k-b', title: 'Toner' }),
                laneId: 'todo',
              },
            ],
          },
          expect.objectContaining({ id: 'k-a' }),
        ],
      },
    });
  });

  it('lê o arquivo em páginas, com o cursor da seguinte', async () => {
    const { service, store } = await loadedStore();
    await store.send({ kind: 'archive-card', cardId: 'k-a' });
    await store.send({ kind: 'archive-card', cardId: 'k-b' });
    service.pageSize = 1;

    const first = await store.readings.archive();
    const second = await store.readings.archive('1');

    expect(first.ok && first.value.items.map((entry) => entry.id)).toEqual([
      'k-b',
    ]);
    expect(first.ok && first.value.nextCursor).toBe('1');
    expect(second.ok && second.value.items.map((entry) => entry.id)).toEqual([
      'k-a',
    ]);
    expect(second.ok && second.value.nextCursor).toBeNull();
  });

  it('não traz o descendente que saiu junto com o card escolhido', async () => {
    const { store } = await loadedStore(
      boardWithTodo([
        { id: 'k-a', title: 'Pai' },
        { id: 'k-b', title: 'Filho', parentId: 'k-a' },
      ]),
    );
    await store.send({ kind: 'archive-card', cardId: 'k-a' });

    const read = await store.readings.archive();

    expect(read.ok && read.value.items.map((entry) => entry.id)).toEqual([
      'k-a',
    ]);
  });

  it('lê como vazia a data de arquivamento que o serviço não informou', async () => {
    const { service, store } = await loadedStore();
    const card = await service.cards.viewCard({
      workspaceId: WORKSPACE_ID,
      cardId: 'k-a',
    });
    vi.spyOn(service.cards, 'listArchive').mockResolvedValueOnce(
      succeeded({ items: card.ok ? [card.value] : [], nextCursor: null }),
    );

    const read = await store.readings.archive();

    expect(read.ok && read.value.items[0].archivedAt).toBe('');
  });

  it('devolve o texto da falha da leitura', async () => {
    const { service, store } = await loadedStore();
    service.failNext('listArchive', { kind: 'server' });

    const read = await store.readings.archive();

    expect(read).toEqual({
      ok: false,
      message: expect.stringContaining('problema'),
    });
  });
});

describe('readings.relations', () => {
  it('lê a outra ponta da relação como está agora, inclusive se foi arquivada', async () => {
    const { service, store } = await loadedStore();
    service.seed(OTHER_BOARD_SEED);
    await store.send({
      kind: 'relation',
      cardId: 'k-a',
      relatedCardId: 'k-x',
      on: true,
    });

    const open = await store.readings.relations('k-a');
    await service.cards.archiveCard({
      workspaceId: WORKSPACE_ID,
      cardId: 'k-x',
      idempotencyKey: 'por-fora',
    });
    const archived = await store.readings.relations('k-a');

    expect(open).toEqual({
      ok: true,
      value: [
        {
          boardId: 'b-2',
          boardName: 'Operação',
          cardId: 'k-x',
          key: expect.stringMatching(/^OP-\d+$/),
          title: 'Pedido externo',
          archived: false,
        },
      ],
    });
    expect(archived.ok && archived.value[0].archived).toBe(true);
  });

  it('devolve o texto da falha da leitura', async () => {
    const { service, store } = await loadedStore();
    service.failNext('listRelations', { kind: 'network' });

    const read = await store.readings.relations('k-a');

    expect(read.ok).toBe(false);
    expect(methods(service).at(-1)).toBe('listRelations');
  });
});
