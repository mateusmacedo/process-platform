import type { BindingData } from '@/shared/api/binding-contract';
import { nextStartText } from '@/shared/process/next-start';
import type { ProcessStart } from '@/shared/process/process-starts';

/** O que falta saber do desenho para o vínculo: o nome do Início escolhido ou o tempo dos Inícios por evento. */
export function needsVersionStarts({ trigger }: BindingData): boolean {
  return (
    trigger.startNodeId !== undefined ||
    (trigger.starts ?? []).some(({ kind }) => kind === 'timer')
  );
}

export interface StartLinesParams {
  readonly binding: BindingData;
  /** Os Inícios da versão vinculada. */
  readonly starts: readonly ProcessStart[];
  readonly now: Date;
}

/** O Início por onde o vínculo por coluna começa ou, no vínculo por evento, a próxima vez de cada Início por tempo. */
export function startLines(params: StartLinesParams): readonly string[] {
  const { binding, starts, now } = params;
  const { startNodeId } = binding.trigger;
  if (startNodeId !== undefined) {
    const chosen = starts.find(({ nodeId }) => nodeId === startNodeId);
    return chosen === undefined ? [] : [`Começa pelo Início "${chosen.name}".`];
  }
  const activatedAt = new Date(binding.activatedAt);
  return starts.flatMap(({ name, events }) =>
    events.flatMap(({ timer }) =>
      timer === undefined
        ? []
        : [`${name}: ${nextStartText({ timer, activatedAt, now })}.`],
    ),
  );
}
