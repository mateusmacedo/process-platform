import {
  isFilledText,
  knownOption,
  type UnknownRecord,
} from '@/shared/process/stored-values';
import type {
  ErrorCaughtEffect,
  ErrorEffect,
  ErrorOrigin,
  ErrorPropagatedEffect,
  ErrorThrownEffect,
  ErrorUnresolvedEffect,
} from './process-simulation-error-contract';
import { nameOf, recordOrEmpty, textOrNull } from './process-simulation-values';

const ORIGINS: readonly ErrorOrigin[] = ['event', 'activity', 'child'];

function toErrorThrown(value: UnknownRecord): ErrorThrownEffect | null {
  const { step, errorName } = value;
  const origin = knownOption({ value: value.origin, options: ORIGINS });
  if (!isFilledText(step) || !isFilledText(errorName) || !origin) {
    return null;
  }
  return {
    type: 'error-thrown',
    step,
    name: nameOf(value, step),
    errorCode: textOrNull(value.errorCode),
    errorName,
    origin,
  };
}

function toErrorCaught(value: UnknownRecord): ErrorCaughtEffect | null {
  const { step, exception } = value;
  if (!isFilledText(step) || !isFilledText(exception)) {
    return null;
  }
  return {
    type: 'error-caught',
    step,
    name: nameOf(value, step),
    exception,
    exceptionName: textOrNull(value.exceptionName) ?? exception,
    errorCode: textOrNull(value.errorCode),
  };
}

function toErrorUnresolved(value: UnknownRecord): ErrorUnresolvedEffect | null {
  const { step, token, errorName } = value;
  const origin = knownOption({ value: value.origin, options: ORIGINS });
  if (
    !isFilledText(step) ||
    !isFilledText(token) ||
    !isFilledText(errorName) ||
    !origin
  ) {
    return null;
  }
  return {
    type: 'error-unresolved',
    step,
    name: nameOf(value, step),
    token,
    errorCode: textOrNull(value.errorCode),
    errorName,
    origin,
  };
}

function toErrorPropagated(value: UnknownRecord): ErrorPropagatedEffect | null {
  const { errorName } = value;
  if (!isFilledText(errorName)) {
    return null;
  }
  return {
    type: 'error-propagated',
    errorCode: textOrNull(value.errorCode),
    errorName,
    values: recordOrEmpty(value.values),
  };
}

type ErrorEffectReader = (value: UnknownRecord) => ErrorEffect | null;

export const ERROR_EFFECT_READERS: Readonly<Record<string, ErrorEffectReader>> =
  {
    'error-thrown': toErrorThrown,
    'error-caught': toErrorCaught,
    'error-unresolved': toErrorUnresolved,
    'error-propagated': toErrorPropagated,
  };
