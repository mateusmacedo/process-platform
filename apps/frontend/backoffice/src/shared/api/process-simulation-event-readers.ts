import {
  isFilledText,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import type {
  CorrelationCalculatedEffect,
  CorrelationMessageOrigin,
  CorrelationUpdatedEffect,
  EscalationCaughtEffect,
  EscalationOrigin,
  EscalationPropagatedEffect,
  EscalationThrownEffect,
  EscalationUnresolvedEffect,
  EventTrailEffect,
  MessageCaughtEffect,
  MessageMismatchedEffect,
  MessageSentEffect,
  MessageWaitEffect,
  SignalCaughtEffect,
  SignalThrownEffect,
  SubscriptionEffect,
} from './process-simulation-event-contract';
import { nameOf, recordOrEmpty, textOrNull } from './process-simulation-values';

const ORIGINS: readonly EscalationOrigin[] = ['event', 'child'];

const KEY_ORIGINS: readonly CorrelationMessageOrigin[] = ['sent', 'received'];

function toEscalationThrown(
  value: UnknownRecord,
): EscalationThrownEffect | null {
  const { step, escalationName } = value;
  const origin = knownOption({ value: value.origin, options: ORIGINS });
  if (!isFilledText(step) || !isFilledText(escalationName) || !origin) {
    return null;
  }
  return {
    type: 'escalation-thrown',
    step,
    name: nameOf(value, step),
    escalationCode: textOrNull(value.escalationCode),
    escalationName,
    origin,
  };
}

function toEscalationCaught(
  value: UnknownRecord,
): EscalationCaughtEffect | null {
  const { step, exception } = value;
  if (!isFilledText(step) || !isFilledText(exception)) {
    return null;
  }
  return {
    type: 'escalation-caught',
    step,
    name: nameOf(value, step),
    exception,
    exceptionName: textOrNull(value.exceptionName) ?? exception,
    escalationCode: textOrNull(value.escalationCode),
    interrupting: value.interrupting === true,
  };
}

function toEscalationUnresolved(
  value: UnknownRecord,
): EscalationUnresolvedEffect | null {
  const { step, escalationName } = value;
  const origin = knownOption({ value: value.origin, options: ORIGINS });
  if (!isFilledText(step) || !isFilledText(escalationName) || !origin) {
    return null;
  }
  return {
    type: 'escalation-unresolved',
    step,
    name: nameOf(value, step),
    escalationCode: textOrNull(value.escalationCode),
    escalationName,
    origin,
  };
}

function toEscalationPropagated(
  value: UnknownRecord,
): EscalationPropagatedEffect | null {
  const { escalationName } = value;
  if (!isFilledText(escalationName)) {
    return null;
  }
  return {
    type: 'escalation-propagated',
    escalationCode: textOrNull(value.escalationCode),
    escalationName,
    values: recordOrEmpty(value.values),
  };
}

function toSignalThrown(value: UnknownRecord): SignalThrownEffect | null {
  const { step, signalName } = value;
  if (!isFilledText(step) || !isFilledText(signalName)) {
    return null;
  }
  return {
    type: 'signal-thrown',
    step,
    name: nameOf(value, step),
    signalName,
    values: recordOrEmpty(value.values),
  };
}

function toSignalCaught(value: UnknownRecord): SignalCaughtEffect | null {
  const { step, exception, signalName } = value;
  if (
    !isFilledText(step) ||
    !isFilledText(exception) ||
    !isFilledText(signalName)
  ) {
    return null;
  }
  return {
    type: 'signal-caught',
    step,
    name: nameOf(value, step),
    exception,
    exceptionName: textOrNull(value.exceptionName) ?? exception,
    signalName,
    interrupting: value.interrupting === true,
  };
}

function toSubscription(value: UnknownRecord): SubscriptionEffect | null {
  const { type, step, token } = value;
  const known =
    type === 'subscription-opened' || type === 'subscription-closed';
  if (!known || !isFilledText(step) || !isFilledText(token)) {
    return null;
  }
  return { type, step, token, signalName: textOrNull(value.signalName) };
}

/** Os textos da lista; o que não é texto fica de fora. */
function textsOf(value: unknown): string[] {
  return Array.isArray(value) ? value.filter(isFilledText) : [];
}

function toMessageSent(value: UnknownRecord): MessageSentEffect | null {
  const { step, messageName } = value;
  if (!isFilledText(step) || !isFilledText(messageName)) {
    return null;
  }
  return {
    type: 'message-sent',
    step,
    name: nameOf(value, step),
    messageName,
    values: recordOrEmpty(value.values),
  };
}

function toMessageCaught(value: UnknownRecord): MessageCaughtEffect | null {
  const { step, exception, messageName } = value;
  if (
    !isFilledText(step) ||
    !isFilledText(exception) ||
    !isFilledText(messageName)
  ) {
    return null;
  }
  return {
    type: 'message-caught',
    step,
    name: nameOf(value, step),
    exception,
    exceptionName: textOrNull(value.exceptionName) ?? exception,
    messageName,
    interrupting: value.interrupting === true,
    cancelledActivities: textsOf(value.cancelledActivities),
  };
}

function toMessageMismatched(
  value: UnknownRecord,
): MessageMismatchedEffect | null {
  const { step, messageName } = value;
  if (!isFilledText(step) || !isFilledText(messageName)) {
    return null;
  }
  return {
    type: 'message-mismatched',
    step,
    name: nameOf(value, step),
    messageName,
    fields: textsOf(value.fields),
  };
}

function toMessageWait(value: UnknownRecord): MessageWaitEffect | null {
  const { type, step, token, messageName } = value;
  const known =
    type === 'message-wait-opened' || type === 'message-wait-closed';
  if (
    !known ||
    !isFilledText(step) ||
    !isFilledText(token) ||
    !isFilledText(messageName)
  ) {
    return null;
  }
  const exception = textOrNull(value.exception);
  return { type, step, token, exception, messageName };
}

function toCorrelationCalculated(
  value: UnknownRecord,
): CorrelationCalculatedEffect | null {
  const { step, key } = value;
  if (!isFilledText(key)) {
    return null;
  }
  return {
    type: 'correlation-updated',
    key,
    keyName: textOrNull(value.keyName) ?? key,
    origin: 'context',
    ...(isFilledText(step) && {
      calledBy: { step, name: nameOf(value, step) },
    }),
  };
}

function toCorrelationUpdated(
  value: UnknownRecord,
): CorrelationUpdatedEffect | null {
  if (value.origin === 'context') {
    return toCorrelationCalculated(value);
  }
  const { step, messageName, key } = value;
  const origin = knownOption({ value: value.origin, options: KEY_ORIGINS });
  if (
    !isFilledText(step) ||
    !isFilledText(messageName) ||
    !isFilledText(key) ||
    origin === undefined
  ) {
    return null;
  }
  return {
    type: 'correlation-updated',
    step,
    name: nameOf(value, step),
    messageName,
    key,
    keyName: textOrNull(value.keyName) ?? key,
    origin,
  };
}

type EventEffectReader = (value: UnknownRecord) => EventTrailEffect | null;

export const EVENT_EFFECT_READERS: Readonly<Record<string, EventEffectReader>> =
  {
    'escalation-thrown': toEscalationThrown,
    'escalation-caught': toEscalationCaught,
    'escalation-unresolved': toEscalationUnresolved,
    'escalation-propagated': toEscalationPropagated,
    'signal-thrown': toSignalThrown,
    'signal-caught': toSignalCaught,
    'subscription-opened': toSubscription,
    'subscription-closed': toSubscription,
    'message-sent': toMessageSent,
    'message-caught': toMessageCaught,
    'message-mismatched': toMessageMismatched,
    'message-wait-opened': toMessageWait,
    'message-wait-closed': toMessageWait,
    'correlation-updated': toCorrelationUpdated,
  };
