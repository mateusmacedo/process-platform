import { isFilledText, isRecord } from '@/shared/process/stored-values';

/** A borda presa à etapa, que escuta o sinal ou espera a mensagem por ela. */
export interface RunStepException {
  readonly id: string;
  /** Vazio na borda sem nome no desenho. */
  readonly name: string;
  readonly interrupting: boolean;
}

/** Um sinal que a execução escuta agora: pela espera da própria etapa ou por uma borda presa a ela. */
export interface RunSignalSubscription {
  /** A ativação que escuta; a do subprocesso embutido não está entre as etapas em curso da execução. */
  readonly activationId: string;
  /** O endereço da etapa no desenho, com os subprocessos separados por `/`. */
  readonly step: string;
  readonly stepName: string;
  /** O nome do sinal; `null` é a escuta de qualquer sinal. */
  readonly signalName: string | null;
  /** A borda que escuta; `null` quando quem escuta é a própria etapa. */
  readonly exception: RunStepException | null;
}

/** Lê a borda que escuta ou espera; `null` quando ela falta ou sai do formato. */
export function toStepException(value: unknown): RunStepException | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.id) ||
    typeof value.interrupting !== 'boolean'
  ) {
    return null;
  }
  return {
    id: value.id,
    name: isFilledText(value.name) ? value.name : '',
    interrupting: value.interrupting,
  };
}

/**
 * Lê um sinal escutado do contrato do `run`; `null` quando ele sai do formato. O nome do sinal que falta não vira a
 * escuta de qualquer sinal: só o `null` do contrato diz isso.
 */
export function toSignalSubscription(
  value: unknown,
): RunSignalSubscription | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.activationId) ||
    !isFilledText(value.step)
  ) {
    return null;
  }
  const { signalName } = value;
  if (signalName !== null && !isFilledText(signalName)) {
    return null;
  }
  const exception = toStepException(value.exception);
  if (value.exception !== null && exception === null) {
    return null;
  }
  return {
    activationId: value.activationId,
    step: value.step,
    stepName: isFilledText(value.stepName) ? value.stepName : value.step,
    signalName,
    exception,
  };
}
