import type { CollectionItem } from '@/shared/process/collection-item';
import type { StepInstance } from '@/shared/process/step-instance';
import type { StepStates } from '@/shared/process/step-marks';
import type { UnknownRecord } from '@/shared/process/stored-values';
import type { RunBoundary } from './run-boundaries-contract';
import type { RunCorrelationKey } from './run-correlation-contract';
import type { RunProcessData } from './run-data-contract';
import type { RunMessageSubscription } from './run-messages-contract';
import type { RunSignalSubscription } from './run-signals-contract';
import type { RunStart } from './run-start-contract';

/** O ciclo de vida da execução: ativa, pausada, em cancelamento ou encerrada. */
export type RunLifecycle = 'active' | 'paused' | 'cancelling' | 'closed';

export const RUN_LIFECYCLES: readonly RunLifecycle[] = [
  'active',
  'paused',
  'cancelling',
  'closed',
];

/**
 * O que a etapa em curso espera: uma pessoa (pela tarefa), o quadro aplicar um marco, o vencimento de um temporizador,
 * um sinal, uma mensagem declarada, uma pessoa resolver um incidente, a execução filha acabar ou a atividade automática
 * terminar.
 */
export type ActivationWaiting =
  | 'person'
  | 'milestone'
  | 'time'
  | 'signal'
  | 'message'
  | 'incident'
  | 'child'
  | 'activity';

/** Como a execução começou: pela coluna de início do vínculo ou à mão, no cartão. */
export type RunTrigger = 'column' | 'manual' | 'automation' | 'event';

/** O pedido de uma pessoa que o motor ainda não confirmou. */
export type PendingKind = 'cancel' | 'pause' | 'resume';

/** Por que a execução acabou: chegou ao fim, foi cancelada, falhou ou foi migrada para outra execução. */
export type ClosingCause = 'completed' | 'cancelled' | 'failed' | 'migrated';

export type OutcomeKind =
  | 'completed'
  | 'rejected'
  | 'cancelled'
  | 'expired'
  | 'other';

/** Uma etapa em curso da execução; a que espera pessoa traz a tarefa. */
export interface RunActivation {
  /** O identificador da ativação, que o pedido de sinal usa para dizer qual etapa recebe; vazio quando o serviço não o enviou. */
  readonly activationId: string;
  /** No formato `<runId>.<activationId>`; `null` na etapa que não espera pessoa (marco, temporizador, sinal, mensagem). */
  readonly taskId: string | null;
  /** O endereço da etapa no desenho, com os subprocessos separados por `/`. */
  readonly step: string;
  readonly stepName: string;
  readonly waiting: ActivationWaiting;
  readonly milestone: string | null;
  /** O vencimento da espera (ISO 8601), como o do temporizador ou o prazo do sinal; sem ele, a espera não tem vencimento conhecido. */
  readonly dueAt?: string;
  /** O evento que a etapa de sinal espera; sem ele, o nó não define o evento e quem registra o sinal o informa. */
  readonly eventName?: string;
  /** O item do "para cada" que a etapa resolve; sem ele, a etapa não é de um item. */
  readonly item?: CollectionItem;
  /** O incidente que a etapa `incident` espera resolver; sem ele, a etapa não é de um incidente. */
  readonly incidentId?: string;
  /** A execução filha que a etapa `child` espera terminar; sem ela, a etapa não é de uma filha. */
  readonly childRunId?: string;
  /** O título da atividade que a etapa `activity` executa; sem ele, a etapa não diz qual atividade é. */
  readonly activityTitle?: string;
  /** O endereço da etapa concluída que esta ativação desfaz (compensação); sem ele, a ativação não é de uma compensação. */
  readonly compensationOf?: string;
  /** Se a tarefa é avulsa: quem conduz a execução a pediu, e ela não tem etapa no desenho. */
  readonly adHoc?: true;
  /**
   * Os eventos de borda da etapa que ainda podem disparar; no "para cada", só a ativação do item aberto mais antigo os
   * traz. Sem a lista, o serviço não os informou.
   */
  readonly boundaries?: readonly RunBoundary[];
  /** A instância da etapa que se repete que esta ativação é; sem ela, a etapa não se repete. */
  readonly repetition?: StepInstance;
}

export interface RunPending {
  readonly kind: PendingKind;
  readonly requestedBy: string;
  readonly reason: string | null;
  readonly requestedAt: string;
}

/** O desfecho nomeado do Fim que encerrou a execução. */
export interface RunOutcome {
  readonly kind: OutcomeKind;
  readonly label: string;
}

/** O Fim com término que encerrou a execução. */
export interface RunTermination {
  /** O endereço do Fim. */
  readonly step: string;
  readonly name: string;
}

export interface RunClosing {
  readonly cause: ClosingCause;
  readonly outcome: RunOutcome | null;
  readonly reason: string | null;
  readonly closedAt: string;
  /** Só na execução que um Fim com término encerrou. */
  readonly termination?: RunTermination;
}

/** A execução como o serviço `run` a devolve: ciclo de vida, etapas em curso, pedido pendente, encerramento e versão. */
export interface RunData {
  readonly runId: string;
  readonly cardId: string;
  readonly boardId: string;
  readonly processId: string;
  readonly processVersion: number;
  readonly processName: string | null;
  readonly bindingKey: string;
  readonly bindingVersion: number;
  readonly milestones: readonly string[];
  readonly trigger: RunTrigger;
  /** O Início por onde a execução entrou; ausente na execução que não o traz. */
  readonly start?: RunStart;
  readonly startedBy: string;
  readonly startedAt: string;
  readonly lifecycle: RunLifecycle;
  readonly activations: readonly RunActivation[];
  /** Os eventos de borda armados nos subprocessos desenhados por dentro, que não são etapa em curso. */
  readonly blockBoundaries?: readonly RunBoundary[];
  /** Os sinais que a execução escuta agora, pela espera de cada etapa e pelas bordas dela; vazia sem escuta. */
  readonly signalSubscriptions: readonly RunSignalSubscription[];
  /** As mensagens que a execução espera agora, pela espera de cada etapa e pelas bordas dela; vazia sem espera. */
  readonly messageSubscriptions: readonly RunMessageSubscription[];
  /** As chaves de correlação que a execução já preencheu ou não conseguiu calcular; vazia sem nenhuma. */
  readonly correlationKeys: readonly RunCorrelationKey[];
  /** O estado de cada etapa depois do último passo, para o diagrama; `null` antes do primeiro passo e nas execuções antigas. */
  readonly stepStates: StepStates | null;
  /** O que cada etapa deixou para as seguintes; `null` antes do primeiro passo e nas execuções antigas. */
  readonly data: RunProcessData | null;
  readonly pending: RunPending | null;
  readonly closing: RunClosing | null;
  /** A execução mãe, quando esta é uma execução filha de um subprocesso; `null` na execução que não é filha. */
  readonly parentRunId: string | null;
  /** A etapa da mãe (`activationId`) que originou esta filha; `null` na execução que não é filha. */
  readonly parentActivationId: string | null;
  /** A execução de origem, quando esta foi criada por uma migração; `null` na execução que não veio de migração. */
  readonly migratedFrom?: string | null;
  /** A execução que recebeu o trabalho desta, quando ela foi migrada; `null` enquanto não foi migrada. */
  readonly migratedTo?: string | null;
}

/** Um fato da linha do tempo da execução, como o serviço o gravou. */
export interface TimelineEntry {
  readonly eventId: string;
  /** O tipo do fato, como `run.step-decided.v1`. */
  readonly type: string;
  readonly occurredAt: string;
  readonly actor: string;
  readonly body: UnknownRecord;
}

/** O recibo que o serviço devolve ao aceitar um sinal: a ativação, o evento e quando o pedido foi recebido. */
export interface SignalReceipt {
  readonly activationId: string;
  readonly eventName: string;
  readonly receivedAt: string;
}
