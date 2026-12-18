import { toActivityEntry } from './card-extras-contract';

const ENTRY = {
  eventId: 'evento-1',
  type: 'card.moved.v1',
  occurredAt: '2026-12-17T12:00:00Z',
  actor: 'system',
  correlationId: 'correlacao-1',
  causationId: null,
  body: {},
};

describe('toActivityEntry com a automação de origem', () => {
  it('lê a automação quando o efeito foi dela', () => {
    expect(
      toActivityEntry({
        ...ENTRY,
        automation: { id: 'aut-1', name: 'Pai acompanha os filhos' },
      }),
    ).toMatchObject({
      eventId: 'evento-1',
      automation: { id: 'aut-1', name: 'Pai acompanha os filhos' },
    });
  });

  it('não traz o campo quando uma pessoa fez o efeito', () => {
    const entry = toActivityEntry(ENTRY);

    expect(entry).not.toBeNull();
    expect(entry).not.toHaveProperty('automation');
  });

  it('recusa o registro quando a automação vem sem nome ou nula', () => {
    expect(
      toActivityEntry({ ...ENTRY, automation: { id: 'aut-1' } }),
    ).toBeNull();
    expect(toActivityEntry({ ...ENTRY, automation: null })).toBeNull();
  });
});
