import { READINGS_MEMBERS, READINGS_SEED } from './board-readings-test-data';
import type { FakeBoardService } from './board-service-test-kit';
import { loadedStore, setupStore } from './command-store-test-kit';

function peopleCalls(service: FakeBoardService): number {
  return service.calls.filter((call) => call.method === 'workspace').length;
}

describe('readings.activity', () => {
  it('lê o histórico em uma frase, com quem agiu e o nome das colunas e dos tipos', async () => {
    const { service, store } = await loadedStore(READINGS_SEED);
    service.seedMembers(READINGS_MEMBERS);
    service.seedActivity({
      cardId: 'k-a',
      entries: [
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
      ],
    });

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
    const { service, store } = await loadedStore(READINGS_SEED);
    service.seedActivity({
      cardId: 'k-a',
      entries: [
        { type: 'card.created.v1', body: { columnId: 'todo' } },
        { type: 'card.description-changed.v1' },
        { type: 'card.due-cleared.v1' },
      ],
    });
    service.setPageSize(2);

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
    const { service, store } = setupStore(READINGS_SEED);
    service.seedActivity({
      cardId: 'k-a',
      entries: [
        {
          type: 'card.moved.v1',
          body: { fromColumnId: 'todo', toColumnId: 'done' },
        },
      ],
    });

    const read = await store.readings.activity({ cardId: 'k-a' });

    expect(read.ok && read.value.items[0].text).toBe(
      'Movido de uma coluna removida para uma coluna removida.',
    );
  });

  it('devolve o texto da falha da leitura', async () => {
    const { service, store } = await loadedStore(READINGS_SEED);
    service.failNext({ method: 'listActivity', failure: { kind: 'network' } });

    const read = await store.readings.activity({ cardId: 'k-a' });

    expect(read.ok).toBe(false);
  });
});

describe('readings.people', () => {
  it('lê as pessoas do espaço uma só vez, para as leituras que dão nome a quem agiu', async () => {
    const { service, store } = await loadedStore(READINGS_SEED);
    service.seedMembers(READINGS_MEMBERS);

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
    const { service, store } = await loadedStore(READINGS_SEED);
    service.seedMembers(READINGS_MEMBERS);
    service.failNext({ method: 'workspace', failure: { kind: 'network' } });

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
    const { service, store } = await loadedStore(READINGS_SEED);
    service.seedMembers(READINGS_MEMBERS);
    service.failNext({ method: 'workspace', failure: { kind: 'network' } });

    const without = await store.readings.comments({ cardId: 'k-a' });
    const retried = await store.readings.comments({ cardId: 'k-a' });

    expect(
      without.ok && without.value.items.map((item) => item.author),
    ).toEqual(Array(3).fill('Pessoa fora do espaço'));
    expect(retried.ok && retried.value.items[0].author).toBe('Ana');
    expect(peopleCalls(service)).toBe(2);
  });
});
