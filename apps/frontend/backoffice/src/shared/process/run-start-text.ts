/** Como uma execução começou, em palavras: as mesmas na situação, no cartão e na linha do tempo. */
import type { RunTrigger, TimelineEntry } from '@/shared/api/run-contract';
import { type RunStart, toRunStart } from '@/shared/api/run-start-contract';

import { startedBy } from './start-text';
import { isFilledText } from './stored-values';

/** O Início escolhido no vínculo ou o do evento que ocorreu; sem este fato, a execução começou no único sem gatilho. */
export const START_TAKEN = 'run.start-taken.v1';
export const INPUTS_RECEIVED = 'run.inputs-received.v1';

const TRIGGER_TEXT: Readonly<Record<RunTrigger, string>> = {
  column: 'pela coluna do vínculo',
  manual: 'à mão no cartão',
  automation: 'por uma automação do quadro',
  event: 'por um evento',
};

export interface RunStartFacts {
  readonly trigger: RunTrigger;
  readonly start?: RunStart;
}

/** O complemento de "iniciada": "pela mensagem pedido.recebido, no Início "Pedido chegou"" ou "à mão no cartão". */
export function runStartedText({ trigger, start }: RunStartFacts): string {
  if (start === undefined) {
    return TRIGGER_TEXT[trigger];
  }
  const { name, kind, eventName } = start;
  if (kind !== undefined) {
    return startedBy({ startName: name, event: { kind, eventName } }).trim();
  }
  return `${TRIGGER_TEXT[trigger]},${startedBy({ startName: name })}`;
}

function triggerOf(value: unknown): RunTrigger {
  return typeof value === 'string' && Object.hasOwn(TRIGGER_TEXT, value)
    ? (value as RunTrigger)
    : 'column';
}

/** O começo da execução na linha do tempo (`run.started.v1`). */
export function startedEntryText(entry: TimelineEntry): string {
  const trigger = triggerOf(entry.body.trigger);
  return `Processo iniciado ${runStartedText({ trigger })}`;
}

/** O Início do fato `run.start-taken.v1`; `undefined` em outro fato e no que não traz o endereço dele. */
export function takenStart({
  type,
  body,
}: TimelineEntry): RunStart | undefined {
  return type === START_TAKEN
    ? toRunStart({ ...body, kind: body.trigger })
    : undefined;
}

/** `Começou pela mensagem pedido.recebido, no Início "Pedido chegou"` ou `Começou no Início "Loja"`. */
export function startTakenText(entry: TimelineEntry): string {
  const start = takenStart(entry);
  if (start === undefined) {
    return 'Início do processo escolhido';
  }
  const { name, kind, eventName } = start;
  const event = kind && { kind, eventName };
  return `Começou${startedBy({ startName: name, event })}`;
}

/** Os dados que a execução recebeu de quem a chamou: só os nomes, porque os valores ficam na execução que chama. */
export function inputsReceivedText({ body }: TimelineEntry): string {
  const names = Array.isArray(body.inputs)
    ? body.inputs.filter(isFilledText)
    : [];
  return names.length === 0
    ? 'Dados da chamada recebidos'
    : `Dados da chamada recebidos: ${names.join(', ')}`;
}
