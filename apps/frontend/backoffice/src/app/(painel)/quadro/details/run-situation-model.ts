import type { RunData, TimelineEntry } from '@/shared/api/run-contract';
import type { IncidentData } from '@/shared/api/run-incident-contract';
import type { ChildLink } from '@/shared/process/child-wait';
import { timelineText } from '@/shared/process/timeline-text';
import type { LinkedRunVersions } from '@/shared/process/use-linked-run-version';

import type { BoardLane, CardCapacityWait, CardRunRef } from '../model/board';

/** Em que situação o processo do card está, pelo que o `board` e o `run` dizem. */
export type RunSituationKind =
  | 'saved'
  | 'start-pending'
  | 'waiting-decision'
  | 'running'
  | 'waiting-signal'
  | 'waiting-message'
  | 'waiting-timer'
  | 'incident'
  | 'waiting-child'
  | 'running-activity'
  | 'pause-requested'
  | 'resume-requested'
  | 'paused'
  | 'cancelling'
  | 'compensating'
  | 'failed'
  | 'ended'
  | 'capacity-waiting'
  | 'capacity-expired';

/** A última mudança do processo: quando e o que foi. */
export interface LastChange {
  readonly at: string;
  readonly text: string;
}

/** Os instantes da espera por vaga: a chegada à fila e o prazo (ISO 8601). */
export interface CapacityWaitMoments {
  readonly since: string;
  readonly deadline: string;
}

/** A situação do processo do card, com a causa, a última mudança e o que fazer agora. */
export interface RunSituation {
  readonly kind: RunSituationKind;
  readonly title: string;
  readonly cause: string;
  readonly lastChange?: LastChange;
  readonly nextAction: string;
  /** Só na espera por vaga e no incidente da espera por vaga vencida. */
  readonly capacityWait?: CapacityWaitMoments;
  /** Só na espera por temporizador: o vencimento mais próximo (ISO 8601), quando o serviço o informa. */
  readonly timerDueAt?: string;
  /** Só na espera por sinal: o prazo mais próximo (ISO 8601), quando o nó tem prazo. */
  readonly signalDueAt?: string;
  /** Só na espera por mensagem: o prazo mais próximo (ISO 8601), quando o nó tem prazo. */
  readonly messageDueAt?: string;
  /** Só na espera por execução filha: as filhas que o serviço identificou, para a tela levar até elas. */
  readonly childLinks?: readonly ChildLink[];
}

export interface RunSituationParams {
  /** As versões das execuções de origem e de destino da migração, quando lidas; sem elas, o texto fica sem o número. */
  readonly linkedVersions?: LinkedRunVersions;
  /** A execução reservada no card, como o `board` a guarda. */
  readonly reserved?: CardRunRef;
  /** A execução mostrada: a da reserva ou, sem reserva, a última do card; `null` quando não há nenhuma. */
  readonly run: RunData | null;
  /** O fato mais recente da linha do tempo da execução mostrada. */
  readonly latest?: TimelineEntry;
  /** Se quem vê pode decidir a etapa (`tasks:complete`). */
  readonly canDecide: boolean;
  /**
   * Se quem vê responde por alguma etapa que espera uma pessoa, como o `task` diz em cada tarefa (`eligible`); sem ele,
   * vale a permissão.
   */
  readonly respondsToStep?: boolean;
  /** A espera do card por vaga na coluna do marco, como o `board` a guarda. */
  readonly capacityWait?: CardCapacityWait;
  /** As colunas do quadro, que dão o nome, a ocupação e o limite da coluna da espera. */
  readonly lanes?: readonly BoardLane[];
  /** Se quem vê pode tentar de novo a espera vencida (`boards:update`). */
  readonly canRetryWait?: boolean;
  /** Se quem vê pode registrar o sinal ou a mensagem que uma etapa espera (`executions:manage`). */
  readonly canSignal?: boolean;
  /** Os incidentes abertos da execução mostrada, que dão a causa de cada etapa parada; vazio enquanto não foram lidos. */
  readonly incidents?: readonly IncidentData[];
  /** Se quem vê pode resolver o incidente de uma etapa parada (`executions:manage`). */
  readonly canResolveIncident?: boolean;
}

/** A última mudança do processo, pelo fato mais recente da linha do tempo; sem fato, nenhuma. */
export function lastChangeOf(
  latest: TimelineEntry | undefined,
): LastChange | undefined {
  if (latest === undefined) {
    return undefined;
  }
  return { at: latest.occurredAt, text: timelineText(latest) };
}
