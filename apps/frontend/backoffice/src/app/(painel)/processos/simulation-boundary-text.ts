/** As linhas da trilha sobre o relógio dos eventos de borda. */
import type {
  BoundaryClock,
  BoundaryTrailEffect,
  BoundaryTriggeredEffect,
} from '@/shared/api/process-simulation-boundary-contract';
import type { SimulationEffect } from '@/shared/api/process-simulation-contract';
import {
  cancelledItemsText,
  occurrenceText,
  reachText,
} from '@/shared/process/boundary-text';

import { timerText } from './model/timer-definition';
import { CANCELLED_ACTIVITY } from './simulation-event-text';

/** Quando o relógio vence, "após 2 dias" ou "a cada 1 dia, 3 vezes, ocorrência 2". */
export function clockText(clock: BoundaryClock): string {
  return [timerText(clock), occurrenceText(clock)]
    .filter((part) => part !== null)
    .join(', ');
}

export interface TrailNames {
  /** O nome de cada etapa, pelo endereço dela. */
  readonly steps: ReadonlyMap<string, string>;
  /** O nome de cada evento de borda de tempo, pelo endereço da etapa e o id dele. */
  readonly boundaries: ReadonlyMap<string, string>;
}

interface BoundaryRef {
  readonly step: string;
  readonly exception: string;
}

function boundaryKey({ step, exception }: BoundaryRef): string {
  return `${step}:${exception}`;
}

/**
 * Os nomes que a trilha já disse.
 *
 * WHY: o relógio que arma ou que segue traz só o endereço da etapa, e o que segue nem o nome do evento; os dois nomes
 * vieram antes, na abertura da etapa e no começo da contagem.
 */
export function trailNames(trail: readonly SimulationEffect[]): TrailNames {
  const steps = new Map<string, string>();
  const boundaries = new Map<string, string>();
  for (const effect of trail) {
    if ('step' in effect && 'name' in effect) {
      steps.set(effect.step, effect.name);
    }
    if (effect.type === 'boundary-timer-armed') {
      boundaries.set(boundaryKey(effect), effect.exceptionName);
    }
  }
  return { steps, boundaries };
}

/** O que o disparo deixou para trás: a atividade automática e os itens cancelados. */
function triggeredDetails(effect: BoundaryTriggeredEffect): readonly string[] {
  const activity =
    effect.cancelledActivities.length === 0 ? null : CANCELLED_ACTIVITY;
  return [activity, cancelledItemsText(effect.cancelledItems)].filter(
    (detail) => detail !== null,
  );
}

/** O disparo dito em poucas palavras, "pelo tempo, ocorrência 2". */
export function triggeredReason(effect: BoundaryTriggeredEffect): string {
  const occurrence = occurrenceText(effect);
  return occurrence === null ? 'pelo tempo' : `pelo tempo, ${occurrence}`;
}

export interface BoundaryLine {
  readonly text: string;
  readonly details?: readonly string[];
}

export interface BoundaryLineParams {
  readonly effect: BoundaryTrailEffect;
  readonly names: TrailNames;
}

export function boundaryLineOf({
  effect,
  names,
}: BoundaryLineParams): BoundaryLine {
  const step = names.steps.get(effect.step) ?? effect.step;
  switch (effect.type) {
    case 'boundary-timer-armed':
      return {
        text: `${step}: o tempo do evento de borda ${effect.exceptionName} começou a contar, ${clockText(effect)}.`,
      };
    case 'boundary-timer-carried': {
      const name =
        names.boundaries.get(boundaryKey(effect)) ?? effect.exception;
      return {
        text: `${step}: o tempo do evento de borda ${name} segue contando, sem recomeçar.`,
      };
    }
    case 'boundary-triggered':
      return {
        text: `${effect.name}: evento de borda ${effect.exceptionName} disparado ${triggeredReason(effect)}; ${reachText(effect.interrupting)}.`,
        details: triggeredDetails(effect),
      };
  }
}
