/** O que começa o processo no vínculo em edição, conferido com os Inícios da versão escolhida. */
import type { BindingTriggerKind } from '@/shared/api/binding-trigger-contract';
import {
  eventStarts,
  type ProcessStart,
  plainStarts,
} from '@/shared/process/process-starts';

import type { BindingDraft } from './binding-draft';

export interface TriggerChoiceParams {
  readonly draft: Pick<BindingDraft, 'trigger' | 'startNodeId'>;
  /** Os Inícios da versão escolhida. */
  readonly starts: readonly ProcessStart[];
}

/** O gatilho escolhido ou, enquanto a pessoa não escolhe, o que a versão aceita: a coluna, se ela tiver os dois. */
export function triggerOf({
  draft,
  starts,
}: TriggerChoiceParams): BindingTriggerKind {
  if (draft.trigger !== undefined) {
    return draft.trigger;
  }
  const onlyByEvent =
    plainStarts(starts).length === 0 && eventStarts(starts).length > 0;
  return onlyByEvent ? 'event' : 'column';
}

/** Por que a versão não aceita o gatilho escolhido; `undefined` quando aceita. */
export function triggerProblem(
  params: TriggerChoiceParams,
): string | undefined {
  const { starts } = params;
  const byEvent = eventStarts(starts).length > 0;
  if (triggerOf(params) === 'event') {
    return byEvent
      ? undefined
      : 'Esta versão não tem Início por evento. Desenhe um e publique uma versão nova.';
  }
  return byEvent && plainStarts(starts).length === 0
    ? 'Esta versão só começa por evento.'
    : undefined;
}

/** Os Inícios entre os quais a pessoa escolhe; vazio quando não há o que escolher. */
export function startChoices(
  params: TriggerChoiceParams,
): readonly ProcessStart[] {
  const plain = plainStarts(params.starts);
  return triggerOf(params) === 'column' && plain.length > 1 ? plain : [];
}

/** O Início escolhido entre os da versão; `undefined` quando falta escolher ou não há o que escolher. */
export function chosenStart(
  params: TriggerChoiceParams,
): ProcessStart | undefined {
  return startChoices(params).find(
    ({ nodeId }) => nodeId === params.draft.startNodeId,
  );
}

/** A versão aceita o gatilho, e o Início está escolhido quando há mais de um. */
export function isTriggerReady(params: TriggerChoiceParams): boolean {
  const missingStart =
    startChoices(params).length > 0 && chosenStart(params) === undefined;
  return triggerProblem(params) === undefined && !missingStart;
}
