import { fakeTimelineEntry } from '@/shared/api/run-api-fake';

import { decidedRace } from './event-race-timeline-text';
import type { UnknownRecord } from './stored-values';
import { timelineText } from './timeline-text';

const RACE = {
  step: 'esperar',
  stepName: 'Resposta ou prazo',
  winner: {
    step: 'resposta',
    stepName: 'Resposta chegou',
    trigger: 'message',
  },
  lost: [{ step: 'prazo', stepName: 'Prazo' }],
};

const raceEntry = (body: UnknownRecord) =>
  fakeTimelineEntry({ type: 'run.event-race-decided.v1', body });

describe('Decisão por evento na linha do tempo', () => {
  it('diz o evento que ocorreu primeiro e o que saiu da espera', () => {
    expect(timelineText(raceEntry(RACE))).toBe(
      'Decisão "Resposta ou prazo" seguiu por Resposta chegou, o primeiro evento a ocorrer. Saiu da espera: Prazo.',
    );
  });

  it('usa os endereços quando o fato não traz os nomes, e ignora a perdida ilegível', () => {
    const body = {
      step: 'esperar',
      winner: { step: 'resposta' },
      lost: [{ step: 'prazo' }, { stepName: 'sem endereço' }, 'texto'],
    };

    expect(decidedRace(raceEntry(body))).toEqual({
      gateway: { step: 'esperar', name: 'esperar' },
      winner: { step: 'resposta', name: 'resposta' },
      lost: [{ step: 'prazo', name: 'prazo' }],
    });
    expect(decidedRace(raceEntry({ ...RACE, lost: undefined }))?.lost).toEqual(
      [],
    );
  });

  it('sem a etapa ou o vencedor, diz só que a decisão se resolveu', () => {
    expect(timelineText(raceEntry({}))).toBe('Decisão por evento resolvida');
    expect(decidedRace(raceEntry({ step: 'esperar' }))).toBeUndefined();
    expect(
      decidedRace(raceEntry({ ...RACE, winner: 'resposta' })),
    ).toBeUndefined();
  });

  it('diz por que cada espera da decisão foi retirada', () => {
    const withdrawn = (type: string) =>
      timelineText(
        fakeTimelineEntry({ type, body: { reason: 'event_race_lost' } }),
      );

    expect(withdrawn('run.signal-wait-withdrawn.v1')).toBe(
      'Espera do sinal retirada: outro evento da decisão ocorreu primeiro',
    );
    expect(withdrawn('task.withdrawn.v1')).toBe(
      'Etapa fechada: outro evento da decisão ocorreu primeiro',
    );
    expect(withdrawn('run.timer-withdrawn.v1')).toBe('Temporizador retirado');
  });
});
