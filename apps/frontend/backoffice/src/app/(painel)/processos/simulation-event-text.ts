/** As linhas da trilha sobre escalações, sinais e escutas. */
import type {
  EscalationOrigin,
  EventTrailEffect,
  SubscriptionEffect,
} from '@/shared/api/process-simulation-event-contract';
import type { UnknownRecord } from '@/shared/process/stored-values';

export interface EventLine {
  readonly text: string;
  readonly values?: UnknownRecord;
}

const ORIGIN_TEXT: Readonly<Record<EscalationOrigin, string>> = {
  event: 'pelo evento de lançamento',
  child: 'pelo subprocesso chamado',
};

export interface EscalationNameParams {
  readonly escalationName: string;
  readonly escalationCode: string | null;
}

/** A escalação pelo nome, com o código quando ele diz algo a mais. */
export function escalationLabel(params: EscalationNameParams): string {
  const { escalationName, escalationCode } = params;
  return escalationCode === null || escalationCode === escalationName
    ? escalationName
    : `${escalationName} (${escalationCode})`;
}

function caughtBy(name: string, interrupting: boolean): string {
  const reach = interrupting ? '' : ', sem interromper a atividade';
  return `capturad${name}${reach}`;
}

function subscriptionText(effect: SubscriptionEffect): string {
  const signal =
    effect.signalName === null
      ? 'qualquer sinal'
      : `o sinal ${effect.signalName}`;
  return effect.type === 'subscription-opened'
    ? `Uma etapa passa a escutar ${signal}.`
    : `Uma etapa deixa de escutar ${signal}.`;
}

export function eventLineOf(effect: EventTrailEffect): EventLine {
  switch (effect.type) {
    case 'escalation-thrown':
      return {
        text: `${effect.name}: escalação ${escalationLabel(effect)} lançada ${ORIGIN_TEXT[effect.origin]}.`,
      };
    case 'escalation-caught': {
      const code =
        effect.escalationCode === null ? '' : ` ${effect.escalationCode}`;
      return {
        text: `${effect.name}: escalação${code} ${caughtBy('a', effect.interrupting)}, pela borda ${effect.exceptionName}.`,
      };
    }
    case 'escalation-unresolved':
      return {
        text: `${effect.name}: escalação ${escalationLabel(effect)} sem captura; o caminho segue.`,
      };
    case 'escalation-propagated':
      return {
        text: `Escalação ${escalationLabel(effect)} sem captura: sobe para o processo que chamou.`,
        values: effect.values,
      };
    case 'signal-thrown':
      return {
        text: `${effect.name}: sinal ${effect.signalName} lançado.`,
        values: effect.values,
      };
    case 'signal-caught':
      return {
        text: `${effect.name}: sinal ${effect.signalName} ${caughtBy('o', effect.interrupting)}, pela borda ${effect.exceptionName}.`,
      };
    case 'subscription-opened':
    case 'subscription-closed':
      return { text: subscriptionText(effect) };
  }
}
