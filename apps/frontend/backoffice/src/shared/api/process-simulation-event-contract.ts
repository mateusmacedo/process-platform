/**
 * Os acontecimentos da trilha sobre escalações, sinais e mensagens BPMN, as escutas de sinal e as esperas de mensagem que
 * a simulação abre e fecha, e a chave de correlação que uma mensagem preenche ou que os dados do processo mudam.
 *
 * NOTE: a chave divergente e a que não pôde ser calculada (`correlation-mismatched` e `correlation-not-evaluated`) não são
 * lidas: o serviço manda junto o problema da etapa (`node-problem`), que já diz o motivo e os nomes.
 */
import type { UnknownRecord } from '@/shared/process/stored-values';

/** De onde a escalação veio: um evento de lançamento ou o subprocesso chamado. */
export type EscalationOrigin = 'event' | 'child';

/** A mensagem que preencheu a chave: a que o processo enviou ou a que recebeu. */
export type CorrelationMessageOrigin = 'sent' | 'received';

interface EventEffectOnStep {
  readonly step: string;
  readonly name: string;
}

export interface EscalationThrownEffect extends EventEffectOnStep {
  readonly type: 'escalation-thrown';
  readonly escalationCode: string | null;
  readonly escalationName: string;
  readonly origin: EscalationOrigin;
}

interface CaughtEffect extends EventEffectOnStep {
  /** O id da borda que capturou. */
  readonly exception: string;
  readonly exceptionName: string;
  readonly interrupting: boolean;
}

export interface EscalationCaughtEffect extends CaughtEffect {
  readonly type: 'escalation-caught';
  readonly escalationCode: string | null;
}

/** Sem captura, o caminho segue: a escalação não para a execução. */
export interface EscalationUnresolvedEffect extends EventEffectOnStep {
  readonly type: 'escalation-unresolved';
  readonly escalationCode: string | null;
  readonly escalationName: string;
  readonly origin: EscalationOrigin;
}

export interface EscalationPropagatedEffect {
  readonly type: 'escalation-propagated';
  readonly escalationCode: string | null;
  readonly escalationName: string;
  readonly values: UnknownRecord;
}

export interface SignalThrownEffect extends EventEffectOnStep {
  readonly type: 'signal-thrown';
  readonly signalName: string;
  readonly values: UnknownRecord;
}

export interface SignalCaughtEffect extends CaughtEffect {
  readonly type: 'signal-caught';
  readonly signalName: string;
}

/** A etapa aberta passa a escutar um sinal; sem nome, qualquer um. */
export interface SubscriptionEffect {
  readonly type: 'subscription-opened' | 'subscription-closed';
  readonly step: string;
  readonly token: string;
  readonly signalName: string | null;
}

export interface MessageSentEffect extends EventEffectOnStep {
  readonly type: 'message-sent';
  readonly messageName: string;
  readonly values: UnknownRecord;
}

export interface MessageCaughtEffect extends CaughtEffect {
  readonly type: 'message-caught';
  readonly messageName: string;
  /** As fichas das atividades em curso que a borda interrompeu; vazia quando nenhuma estava no ar. */
  readonly cancelledActivities: readonly string[];
}

/** A carga trouxe campos que não servem à estrutura da mensagem; eles ficam de fora, e a etapa segue. */
export interface MessageMismatchedEffect extends EventEffectOnStep {
  readonly type: 'message-mismatched';
  readonly messageName: string;
  readonly fields: readonly string[];
}

/** A etapa aberta passa a esperar uma mensagem, ou deixa de esperá-la. */
export interface MessageWaitEffect {
  readonly type: 'message-wait-opened' | 'message-wait-closed';
  readonly step: string;
  readonly token: string;
  /** O id da borda que espera; `null` quando é a própria etapa. */
  readonly exception: string | null;
  readonly messageName: string;
}

interface UpdatedKey {
  readonly type: 'correlation-updated';
  /** O id da chave nas definições. */
  readonly key: string;
  readonly keyName: string;
}

/** A mensagem que o processo enviou ou recebeu preencheu uma chave que ainda estava livre. */
export interface CorrelationFilledEffect extends UpdatedKey, EventEffectOnStep {
  readonly messageName: string;
  readonly origin: CorrelationMessageOrigin;
}

/** Os dados do processo mudaram o valor de uma chave que ele calcula: não há mensagem nem etapa que a preencha. */
export interface CorrelationCalculatedEffect extends UpdatedKey {
  readonly origin: 'context';
  /** O subprocesso que chamou o processo dono da chave; ausente quando ela é do próprio processo. */
  readonly calledBy?: EventEffectOnStep;
}

export type CorrelationUpdatedEffect =
  | CorrelationFilledEffect
  | CorrelationCalculatedEffect;

export type MessageTrailEffect =
  | MessageSentEffect
  | MessageCaughtEffect
  | MessageMismatchedEffect
  | MessageWaitEffect
  | CorrelationUpdatedEffect;

export type EventTrailEffect =
  | EscalationThrownEffect
  | EscalationCaughtEffect
  | EscalationUnresolvedEffect
  | EscalationPropagatedEffect
  | SignalThrownEffect
  | SignalCaughtEffect
  | SubscriptionEffect
  | MessageTrailEffect;
