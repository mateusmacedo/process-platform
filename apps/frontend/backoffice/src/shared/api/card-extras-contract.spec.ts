import {
  toActivityEntry,
  toAttachment,
  toAttachments,
  toComment,
  toItems,
  toRelations,
  toRevisedLabel,
} from './card-extras-contract';

describe('toComment', () => {
  it('lê o comentário com o autor e a data', () => {
    expect(
      toComment({
        id: 'm-1',
        cardId: 'k-1',
        authorId: 'p-1',
        text: 'Ok',
        createdAt: '2026-12-01T10:00:00Z',
      }),
    ).toEqual({
      id: 'm-1',
      cardId: 'k-1',
      authorId: 'p-1',
      text: 'Ok',
      createdAt: '2026-12-01T10:00:00Z',
    });
  });

  it('põe texto vazio no que faltar', () => {
    expect(toComment({ id: 'm-1' })).toEqual({
      id: 'm-1',
      cardId: '',
      authorId: '',
      text: '',
      createdAt: '',
    });
  });

  it.each([
    ['o que não é objeto', 'texto'],
    ['o que não tem id', { text: 'Ok' }],
    ['o id vazio', { id: '  ' }],
  ])('não lê %s', (_caso, value) => {
    expect(toComment(value)).toBeNull();
  });
});

describe('toAttachment', () => {
  it('lê o arquivo com o tipo e o tamanho', () => {
    expect(
      toAttachment({
        id: 'a-1',
        cardId: 'k-1',
        name: 'plano.txt',
        kind: 'file',
        mediaType: 'text/plain',
        size: 3,
        addedBy: 'p-1',
        addedAt: '2026-12-01T10:00:00Z',
      }),
    ).toEqual({
      id: 'a-1',
      cardId: 'k-1',
      name: 'plano.txt',
      kind: 'file',
      mediaType: 'text/plain',
      size: 3,
      url: null,
      addedBy: 'p-1',
      addedAt: '2026-12-01T10:00:00Z',
    });
  });

  it('lê o link com o endereço e sem tipo nem tamanho', () => {
    expect(
      toAttachment({ id: 'a-2', kind: 'link', url: 'https://exemplo.com' }),
    ).toMatchObject({
      kind: 'link',
      url: 'https://exemplo.com',
      mediaType: null,
      size: null,
    });
  });

  it('trata como arquivo o tipo de anexo que não conhece e ignora o tamanho inválido', () => {
    expect(toAttachment({ id: 'a-3', kind: 'outro', size: -1 })).toMatchObject({
      kind: 'file',
      size: null,
    });
  });

  it('não lê o anexo sem id', () => {
    expect(toAttachment({ name: 'x' })).toBeNull();
    expect(toAttachment(null)).toBeNull();
  });
});

describe('toActivityEntry', () => {
  it('lê o registro com quem agiu e o corpo do fato', () => {
    expect(
      toActivityEntry({
        eventId: 'e-1',
        type: 'card.moved.v1',
        occurredAt: '2026-12-01T10:00:00Z',
        actor: 'system',
        correlationId: 'c-1',
        causationId: 'c-0',
        body: { toColumnId: 'c-2' },
      }),
    ).toEqual({
      eventId: 'e-1',
      type: 'card.moved.v1',
      occurredAt: '2026-12-01T10:00:00Z',
      actor: 'system',
      correlationId: 'c-1',
      causationId: 'c-0',
      body: { toColumnId: 'c-2' },
    });
  });

  it('põe o padrão no que faltar e usa corpo vazio quando ele não é objeto', () => {
    expect(
      toActivityEntry({ eventId: 'e-1', type: 'card.created.v1', body: [] }),
    ).toEqual({
      eventId: 'e-1',
      type: 'card.created.v1',
      occurredAt: '',
      actor: '',
      correlationId: '',
      causationId: null,
      body: {},
    });
  });

  it.each([
    ['o que não é objeto', 3],
    ['o que não tem id do evento', { type: 'card.created.v1' }],
    ['o que não tem tipo', { eventId: 'e-1' }],
  ])('não lê %s', (_caso, value) => {
    expect(toActivityEntry(value)).toBeNull();
  });
});

describe('toRevisedLabel', () => {
  it('lê a etiqueta com a revisão nova do quadro', () => {
    expect(
      toRevisedLabel({
        id: 'l-1',
        name: 'Urgente',
        color: 'danger',
        revision: 4,
      }),
    ).toEqual({ id: 'l-1', name: 'Urgente', color: 'danger', revision: 4 });
  });

  it.each([
    ['sem a revisão', { id: 'l-1', name: 'A', color: 'danger' }],
    ['com a revisão inválida', { id: 'l-1', color: 'danger', revision: 'x' }],
    ['com a cor desconhecida', { id: 'l-1', color: 'roxo', revision: 1 }],
    ['que não é objeto', 'l-1'],
  ])('não lê a etiqueta %s', (_caso, value) => {
    expect(toRevisedLabel(value)).toBeNull();
  });
});

describe('toItems', () => {
  const readText = (item: unknown) => (typeof item === 'string' ? item : null);

  it('lê a lista sem página', () => {
    expect(toItems({ value: { items: ['a', 'b'] }, read: readText })).toEqual([
      'a',
      'b',
    ]);
  });

  it('lê como vazia a lista que não veio', () => {
    expect(toItems({ value: {}, read: readText })).toEqual([]);
  });

  it('devolve nulo quando algum item não é lido ou o corpo não é objeto', () => {
    expect(toItems({ value: { items: ['a', 1] }, read: readText })).toBeNull();
    expect(toItems({ value: ['a'], read: readText })).toBeNull();
  });
});

describe('toRelations e toAttachments', () => {
  it('leem a lista com o leitor de cada item', () => {
    expect(
      toRelations({ items: [{ cardId: 'k-2', code: 'OP-1', archived: true }] }),
    ).toEqual([
      {
        cardId: 'k-2',
        code: 'OP-1',
        title: '',
        boardId: '',
        boardName: '',
        archived: true,
      },
    ]);
    expect(toAttachments({ items: [{ id: 'a-1' }] })).toHaveLength(1);
  });

  it('devolvem nulo quando um item está fora do contrato', () => {
    expect(toRelations({ items: [{ code: 'OP-1' }] })).toBeNull();
    expect(toAttachments({ items: [{ name: 'x' }] })).toBeNull();
  });
});
