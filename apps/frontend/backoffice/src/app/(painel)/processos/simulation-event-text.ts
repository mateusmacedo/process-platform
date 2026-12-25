/** As linhas da trilha sobre escalações, sinais, mensagens e o que as etapas escutam e esperam. */
import type {
  CorrelationCalculatedEffect,
  CorrelationMessageOrigin,
  CorrelationUpdatedEffect,
  EscalationOrigin,
  EventTrailEffect,
  MessageCaughtEffect,
  MessageMismatchedEffect,
  MessageTrailEffect,
  SubscriptionEffect,
} from '@/shared/api/process-simulation-event-contract';
import type { UnknownRecord } from '@/shared/process/stored-values';

import { keyProperties, propertyName } from './model/correlation';
import type { Declarations } from './model/declarations';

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

/** A borda que interrompe uma atividade em curso não desfaz o que ela já fez. */
export const CANCELLED_ACTIVITY =
  'A atividade em curso foi cancelada, e o efeito dela pode ter ocorrido.';

function messageCaughtText(effect: MessageCaughtEffect): string {
  const caught = caughtBy('a', effect.interrupting);
  const text = `${effect.name}: mensagem ${effect.messageName} ${caught}, pela borda ${effect.exceptionName}.`;
  return effect.cancelledActivities.length === 0
    ? text
    : `${text} ${CANCELLED_ACTIVITY}`;
}

/** Os campos da carga que ficaram de fora, em poucas palavras. */
export function mismatchDetail(effect: MessageMismatchedEffect): string {
  const { messageName, fields } = effect;
  return `a mensagem ${messageName} trouxe campos que não servem à estrutura dela: ${fields.join(', ')}`;
}

const KEY_ORIGIN_TEXT: Readonly<Record<CorrelationMessageOrigin, string>> = {
  sent: 'enviada',
  received: 'recebida',
};

interface EffectParams<T> {
  readonly effect: T;
  /** As definições do processo simulado, que dão o nome das propriedades de uma chave. */
  readonly declarations: Declarations;
}

/** NOTE: as definições de um processo chamado não estão no desenho aberto; da chave dele, a linha só diz o nome. */
function calculatedText({
  effect,
  declarations,
}: EffectParams<CorrelationCalculatedEffect>): string {
  const { keyName, calledBy } = effect;
  if (calledBy !== undefined) {
    return `${calledBy.name}: os dados do processo chamado mudaram a chave de correlação ${keyName}.`;
  }
  const names = keyProperties({ declarations, id: effect.key }).map((id) =>
    propertyName({ declarations, id }),
  );
  const properties = names.length === 0 ? '' : ` (${names.join(', ')})`;
  return `Os dados do processo mudaram a chave de correlação ${keyName}${properties}.`;
}

/** NOTE: a linha diz a chave e o que a mudou; o valor fica na lista das chaves da simulação. */
function correlationText({
  effect,
  declarations,
}: EffectParams<CorrelationUpdatedEffect>): string {
  if (effect.origin === 'context') {
    return calculatedText({ effect, declarations });
  }
  const { name, keyName, messageName, origin } = effect;
  return `${name}: a mensagem ${messageName} ${KEY_ORIGIN_TEXT[origin]} preencheu a chave de correlação ${keyName}.`;
}

function messageLineOf({
  effect,
  declarations,
}: EffectParams<MessageTrailEffect>): EventLine {
  switch (effect.type) {
    case 'message-sent':
      return {
        text: `${effect.name}: mensagem ${effect.messageName} enviada.`,
        values: effect.values,
      };
    case 'message-caught':
      return { text: messageCaughtText(effect) };
    case 'message-mismatched':
      return {
        text: `${effect.name}: ${mismatchDetail(effect)}. Eles ficam de fora.`,
      };
    case 'message-wait-opened':
      return {
        text: `Uma etapa passa a esperar a mensagem ${effect.messageName}.`,
      };
    case 'message-wait-closed':
      return {
        text: `Uma etapa deixa de esperar a mensagem ${effect.messageName}.`,
      };
    case 'correlation-updated':
      return { text: correlationText({ effect, declarations }) };
  }
}

export type EventLineParams = EffectParams<EventTrailEffect>;

export function eventLineOf({
  effect,
  declarations,
}: EventLineParams): EventLine {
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
    default:
      return messageLineOf({ effect, declarations });
  }
}
