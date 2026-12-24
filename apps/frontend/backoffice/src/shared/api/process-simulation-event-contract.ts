/** Os acontecimentos da trilha sobre escalações e sinais BPMN, e as escutas de sinal que a simulação abre e fecha. */
import type { UnknownRecord } from '@/shared/process/stored-values';

/** De onde a escalação veio: um evento de lançamento ou o subprocesso chamado. */
export type EscalationOrigin = 'event' | 'child';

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

export type EventTrailEffect =
  | EscalationThrownEffect
  | EscalationCaughtEffect
  | EscalationUnresolvedEffect
  | EscalationPropagatedEffect
  | SignalThrownEffect
  | SignalCaughtEffect
  | SubscriptionEffect;
