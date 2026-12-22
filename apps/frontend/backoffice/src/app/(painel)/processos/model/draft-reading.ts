import type {
  CancelPropagation,
  ExceptionTrigger,
  ExpiryPolicy,
  StartTrigger,
  TimerMode,
} from './blocks';

/** Leitura de um campo: o valor aceito (ou convertido) e se ele precisou de ajuste. */
export interface Reading<T> {
  readonly value: T | undefined;
  readonly adjusted: boolean;
}

export const ABSENT: Reading<never> = { value: undefined, adjusted: false };
export const DROPPED: Reading<never> = { value: undefined, adjusted: true };

export function kept<T>(value: T): Reading<T> {
  return { value, adjusted: false };
}

export function readText(value: unknown): Reading<string> {
  if (value === undefined) {
    return ABSENT;
  }
  return typeof value === 'string' ? kept(value) : DROPPED;
}

export function isStartTrigger(value: unknown): value is StartTrigger {
  return value === 'manual' || value === 'message' || value === 'schedule';
}

export function isTimerMode(value: unknown): value is TimerMode {
  return value === 'duration' || value === 'until';
}

/**
 * WHY: o máximo de passagens do Laço e o teto do "para cada" ficam como estão, mesmo fora da faixa, para a validação
 * apontar; só o que não é número sai, porque o `process` recusa o documento inteiro com o número em texto.
 */
export function isNumber(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value);
}

export function isExpiryPolicy(value: unknown): value is ExpiryPolicy {
  return (
    value === 'expired-path' ||
    value === 'open-incident' ||
    value === 'reassign'
  );
}

export function isCancelPropagation(
  value: unknown,
): value is CancelPropagation {
  return value === 'cancel' || value === 'let-finish';
}

export function isExceptionTrigger(value: unknown): value is ExceptionTrigger {
  return value === 'error' || value === 'timeout';
}

interface CheckedParams<T> {
  readonly value: unknown;
  readonly isValid: (value: unknown) => value is T;
}

/** Campo com formato próprio (agendamento, data e horário, opção de lista): vale se o verificador aceitar. */
export function readChecked<T>(params: CheckedParams<T>): Reading<T> {
  const { value, isValid } = params;
  if (value === undefined || value === '') {
    return value === '' ? DROPPED : ABSENT;
  }
  return isValid(value) ? kept(value) : DROPPED;
}

export function readBoolean(value: unknown): Reading<boolean> {
  if (value === undefined) {
    return ABSENT;
  }
  return typeof value === 'boolean' ? kept(value) : DROPPED;
}
