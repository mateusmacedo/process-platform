import { isFilledText, isRecord } from '@/shared/process/stored-values';

import { type RunStepException, toStepException } from './run-signals-contract';

/** Uma mensagem que a execução espera agora: pela própria etapa ou por uma borda presa a ela. */
export interface RunMessageSubscription {
  /** A ativação que espera; a do subprocesso embutido não está entre as etapas em curso da execução. */
  readonly activationId: string;
  /** O endereço da etapa no desenho, com os subprocessos separados por `/`. */
  readonly step: string;
  readonly stepName: string;
  readonly messageName: string;
  /** A borda que espera; `null` quando quem espera é a própria etapa. */
  readonly exception: RunStepException | null;
}

/** O recibo que o serviço devolve ao aceitar uma mensagem: a ativação, a mensagem e quando o pedido foi recebido. */
export interface MessageReceipt {
  readonly activationId: string;
  readonly messageName: string;
  readonly receivedAt: string;
}

/** Lê uma mensagem esperada do contrato do `run`; `null` quando ela sai do formato. */
export function toMessageSubscription(
  value: unknown,
): RunMessageSubscription | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.activationId) ||
    !isFilledText(value.step) ||
    !isFilledText(value.messageName)
  ) {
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
    messageName: value.messageName,
    exception,
  };
}

/** Lê o recibo da mensagem; `null` quando ele sai do formato. */
export function toMessageReceipt(value: unknown): MessageReceipt | null {
  if (
    !isRecord(value) ||
    !isFilledText(value.activationId) ||
    !isFilledText(value.messageName)
  ) {
    return null;
  }
  return {
    activationId: value.activationId,
    messageName: value.messageName,
    receivedAt: isFilledText(value.receivedAt) ? value.receivedAt : '',
  };
}
