/** O Início por onde uma execução entrou, como o `run` o devolve na execução. */
import {
  isStartEventKind,
  type StartEventKind,
} from '@/shared/process/start-text';
import { isRecord, optionalText } from '@/shared/process/stored-values';

export interface RunStart {
  /** O endereço do Início no desenho da versão. */
  readonly step: string;
  /** O nome do Início; o endereço, quando o serviço não o traz. */
  readonly name: string;
  /** O evento que começou a execução; ausente no Início sem gatilho. */
  readonly kind?: StartEventKind;
  /** O nome da mensagem ou do sinal; o tempo não tem. */
  readonly eventName?: string;
}

/**
 * Lê o Início da execução; `undefined` na que começou no único Início sem gatilho, que ninguém escolheu.
 *
 * NOTE: o `kind` do Início sem gatilho é `none`, e ele fica de fora.
 */
export function toRunStart(value: unknown): RunStart | undefined {
  const step = isRecord(value) ? optionalText(value.step) : undefined;
  if (!isRecord(value) || step === undefined) {
    return undefined;
  }
  const eventName = optionalText(value.eventName);
  return {
    step,
    name: optionalText(value.stepName) ?? step,
    ...(isStartEventKind(value.kind) && { kind: value.kind }),
    ...(eventName !== undefined && { eventName }),
  };
}
