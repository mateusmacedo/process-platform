/** A Decisão por evento na linha do tempo: o evento que ocorreu primeiro e as esperas que ele fechou. */
import type { TimelineEntry } from '@/shared/api/run-contract';

import { raceLostDetails, raceWonText } from './event-race-text';
import { isRecord, optionalText, type UnknownRecord } from './stored-values';

export const EVENT_RACE_DECIDED = 'run.event-race-decided.v1';

/** Uma etapa da corrida, com o nome que o fato traz. */
export interface RaceStep {
  readonly step: string;
  readonly name: string;
}

export interface DecidedRace {
  readonly gateway: RaceStep;
  readonly winner: RaceStep;
  readonly lost: readonly RaceStep[];
}

function raceStep(value: UnknownRecord): RaceStep | undefined {
  const step = optionalText(value.step);
  return step === undefined
    ? undefined
    : {
        step,
        name: optionalText(value.stepName) ?? step,
      };
}

function lostSteps(value: unknown): readonly RaceStep[] {
  const items = Array.isArray(value) ? value.filter(isRecord) : [];
  return items.flatMap((item) => raceStep(item) ?? []);
}

/** A corrida que o fato decide; `undefined` em outro fato e no que não diz a etapa nem o vencedor. */
export function decidedRace(entry: TimelineEntry): DecidedRace | undefined {
  const { body } = entry;
  const gateway = raceStep(body);
  const winner = isRecord(body.winner) ? raceStep(body.winner) : undefined;
  if (
    entry.type !== EVENT_RACE_DECIDED ||
    gateway === undefined ||
    winner === undefined
  ) {
    return undefined;
  }
  return { gateway, winner, lost: lostSteps(body.lost) };
}

/** `Decisão "Resposta ou prazo" seguiu por Resposta chegou, o primeiro evento a ocorrer. Saiu da espera: Prazo.` */
export function raceDecidedText(entry: TimelineEntry): string {
  const race = decidedRace(entry);
  if (race === undefined) {
    return 'Decisão por evento resolvida';
  }
  const { gateway, winner, lost } = race;
  const won = `Decisão "${gateway.name}" ${raceWonText(winner.name)}`;
  return [won, ...raceLostDetails(lost.map(({ name }) => name))].join('. ');
}
