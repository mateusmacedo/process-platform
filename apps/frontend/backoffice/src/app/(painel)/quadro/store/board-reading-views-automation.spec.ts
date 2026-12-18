import type { ActivityEntryData } from '@/shared/api/card-extras-contract';
import { type ActivityNames, lineOf } from './board-reading-views';

const ENTRY: ActivityEntryData = {
  eventId: 'evento-1',
  type: 'card.created.v1',
  occurredAt: '2026-12-17T12:00:00Z',
  actor: 'system',
  correlationId: 'correlacao-1',
  causationId: null,
  body: {},
};

const NAMES: ActivityNames = {
  nameOf: () => 'Ana',
  cardId: 'card-1',
};

describe('lineOf com a automação de origem', () => {
  it('leva o nome da automação para a linha quando ela fez o efeito', () => {
    const line = lineOf({
      entry: {
        ...ENTRY,
        automation: { id: 'aut-1', name: 'Filho herda do pai' },
      },
      names: NAMES,
      board: () => null,
    });

    expect(line.automation).toBe('Filho herda do pai');
    expect(line.byRule).toBe(true);
  });

  it('não traz a automação quando uma pessoa fez o efeito', () => {
    const line = lineOf({ entry: ENTRY, names: NAMES, board: () => null });

    expect(line).not.toHaveProperty('automation');
  });
});
