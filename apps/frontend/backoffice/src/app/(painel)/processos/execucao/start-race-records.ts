/** O começo da execução e a Decisão por evento como registros das etapas no painel do diagrama. */
import type { TimelineEntry } from '@/shared/api/run-contract';
import { raceLossText } from '@/shared/process/event-race-text';
import {
  type DecidedRace,
  decidedRace,
} from '@/shared/process/event-race-timeline-text';
import { takenStart } from '@/shared/process/run-start-text';
import { startEventText } from '@/shared/process/start-text';

import type { EventRecord } from './run-event-records';

/** O registro no Início por onde a execução entrou, com o evento que a começou. */
function startRecords(entry: TimelineEntry): readonly EventRecord[] {
  const start = takenStart(entry);
  if (start === undefined) {
    return [];
  }
  const { step, name, kind, eventName } = start;
  return [
    {
      stepRef: step,
      name,
      event: {
        at: entry.occurredAt,
        kind: 'started',
        stepRef: step,
        label: name,
        detail: kind && startEventText({ kind, eventName }),
      },
    },
  ];
}

/** O registro na Decisão, com o evento que ocorreu primeiro, e o de cada etapa que saiu da espera. */
function raceRecords(
  at: string,
  { gateway, winner, lost }: DecidedRace,
): readonly EventRecord[] {
  const lossDetail = raceLossText(winner.name);
  return [
    {
      stepRef: gateway.step,
      name: gateway.name,
      event: {
        at,
        kind: 'race-won',
        stepRef: gateway.step,
        label: gateway.name,
        detail: winner.name,
      },
    },
    ...lost.map(
      ({ step, name }): EventRecord => ({
        stepRef: step,
        name,
        event: {
          at,
          kind: 'race-lost',
          stepRef: step,
          label: name,
          detail: lossDetail,
        },
      }),
    ),
  ];
}

/** Os registros do começo e da corrida; outro fato não dá nenhum. */
export function startRaceRecords(entry: TimelineEntry): readonly EventRecord[] {
  const race = decidedRace(entry);
  return race === undefined
    ? startRecords(entry)
    : raceRecords(entry.occurredAt, race);
}
