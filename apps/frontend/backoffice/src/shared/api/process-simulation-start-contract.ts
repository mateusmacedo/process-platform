/** Por onde a simulação começa e a corrida de uma Decisão por evento, no pedido e na trilha. */
import type { StartEventFacts } from '@/shared/process/start-text';
import type { UnknownRecord } from '@/shared/process/stored-values';

/** O Início escolhido; no Início por evento, também o evento que o dispara e os dados que ele leva. */
export interface SimulationStart {
  readonly nodeId: string;
  readonly definitionId?: string;
  readonly values?: UnknownRecord;
}

/** O Início por onde o processo começou. */
export interface StartedAt {
  readonly step: string;
  readonly name: string;
  /** Ausente no Início sem gatilho. */
  readonly event?: StartEventFacts;
}

export interface ProcessStartedEffect {
  readonly type: 'process-started';
  /** Ausente quando o serviço não diz por onde o processo começou. */
  readonly at?: StartedAt;
}

/** Uma espera que saiu porque outro evento da mesma decisão ocorreu primeiro. */
export interface LostWait {
  readonly step: string;
  readonly name: string;
}

/** O primeiro evento de uma Decisão por evento ocorreu, e as outras esperas dela saíram. */
export interface EventRaceDecidedEffect {
  readonly type: 'event-race-decided';
  readonly step: string;
  readonly name: string;
  /** O endereço da espera que ocorreu primeiro. */
  readonly winner: string;
  readonly winnerName: string;
  readonly lost: readonly LostWait[];
}

export type StartTrailEffect = ProcessStartedEffect | EventRaceDecidedEffect;
