import type { TimelineEntry } from '@/shared/api/run-contract';

import { timelineText } from './timeline-text';

function unresolved(body: TimelineEntry['body']): string {
  return timelineText({
    eventId: 'f-1',
    type: 'run.candidates-unresolved.v1',
    occurredAt: '2026-12-25T12:00:00Z',
    actor: 'system',
    body,
  });
}

describe('timelineText: candidatos que faltaram', () => {
  it('diz o lugar, o tipo e o motivo de cada um', () => {
    expect(
      unresolved({
        stepName: 'Aprovar',
        gaps: [
          { position: 1, kind: 'position', reason: 'no_member' },
          { position: 3, kind: 'person', reason: 'query_failed' },
        ],
      }),
    ).toBe(
      'Nem todo candidato da etapa "Aprovar" foi achado: 1º (cargo), ninguém do espaço serve; 3º (pessoa), o diretório do espaço não respondeu',
    );
  });

  it('o motivo e o tipo que o painel não conhece não escondem o candidato', () => {
    expect(
      unresolved({ gaps: [{ position: 2, kind: 'x', reason: 'y' }, 'z'] }),
    ).toBe('Nem todo candidato foi achado: 2º');
  });

  it('sem a lista, diz só o que aconteceu', () => {
    expect(unresolved({ stepName: 'Aprovar' })).toBe(
      'Nem todo candidato da etapa "Aprovar" foi achado',
    );
  });
});
