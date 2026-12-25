import { isRecord, type UnknownRecord } from '@/shared/process/stored-values';

import type {
  CorrelationKey,
  CorrelationProperty,
  CorrelationPropertyBinding,
  CorrelationSubscription,
  RetrievalExpression,
} from './declarations';
import {
  compact,
  isText,
  optional,
  readBase,
  readList,
  type Tally,
} from './draft-members';

/** WHY: o id da expressão é opcional, e a leitura comum o exige; sem ele, vale um provisório, que não é gravado. */
function readExpressionBase(value: UnknownRecord, tally: Tally) {
  const hasId = isText(value.id) && value.id !== '';
  const base = readBase(hasId ? value : { ...value, id: 'expressao' }, tally);
  return { ...base, id: hasId ? base?.id : undefined };
}

function readRetrievalExpression(
  value: unknown,
  tally: Tally,
): RetrievalExpression | null {
  if (!isRecord(value)) {
    return null;
  }
  const { messageRef, messagePath } = value;
  if (!isText(messageRef) || !isText(messagePath)) {
    return null;
  }
  const record = value;
  return compact({
    ...readExpressionBase(value, tally),
    messageRef,
    messagePath,
    language: optional({ record, member: 'language', isValid: isText, tally }),
  });
}

export function readCorrelationProperty(
  value: unknown,
  tally: Tally,
): CorrelationProperty | null {
  const base = isRecord(value) ? readBase(value, tally) : null;
  if (!isRecord(value) || base === null) {
    return null;
  }
  const record = value;
  return compact({
    ...base,
    name: optional({ record, member: 'name', isValid: isText, tally }),
    type: optional({ record, member: 'type', isValid: isText, tally }),
    retrievalExpressions: readList({
      value: value.retrievalExpressions,
      read: readRetrievalExpression,
      tally,
    }),
  });
}

export function readCorrelationKey(
  value: unknown,
  tally: Tally,
): CorrelationKey | null {
  const base = isRecord(value) ? readBase(value, tally) : null;
  if (!isRecord(value) || base === null) {
    return null;
  }
  return compact({
    ...base,
    name: optional({ record: value, member: 'name', isValid: isText, tally }),
    correlationPropertyRefs: readList({
      value: value.correlationPropertyRefs,
      read: (ref) => (isText(ref) && ref !== '' ? ref : null),
      tally,
    }),
  });
}

function readPropertyBinding(
  value: unknown,
  tally: Tally,
): CorrelationPropertyBinding | null {
  if (!isRecord(value)) {
    return null;
  }
  const { correlationPropertyRef, dataPath } = value;
  if (!isText(correlationPropertyRef) || !isText(dataPath)) {
    return null;
  }
  const record = value;
  return compact({
    ...readExpressionBase(value, tally),
    correlationPropertyRef,
    dataPath,
    language: optional({ record, member: 'language', isValid: isText, tally }),
  });
}

export function readCorrelationSubscription(
  value: unknown,
  tally: Tally,
): CorrelationSubscription | null {
  const base = isRecord(value) ? readBase(value, tally) : null;
  if (!isRecord(value) || base === null || !isText(value.correlationKeyRef)) {
    return null;
  }
  const { bindings } = value;
  return {
    ...base,
    correlationKeyRef: value.correlationKeyRef,
    bindings: readList({ value: bindings, read: readPropertyBinding, tally }),
  };
}
