import { useMemo, useState } from 'react';

import type { SuggestionPart } from '@/shared/api/assistance-contract';

import { type ItemRef, itemKey } from './model/item-ref';
import type { AssigneeChoice } from './model/materialize';
import { selectSteps } from './model/proposal-selection';
import { proposalSteps } from './model/proposal-steps';

/** O que a pessoa deixa de fora da proposta e quem ela escolhe como responsável. */
export function useProposalSelection(parts: readonly SuggestionPart[]) {
  const [excluded, setExcluded] = useState<readonly ItemRef[]>([]);
  const [choices, setChoices] = useState<ReadonlyMap<string, AssigneeChoice>>(
    () => new Map(),
  );

  const steps = useMemo(() => proposalSteps(parts), [parts]);
  const dropped = useMemo(
    () => selectSteps({ steps, excluded }).dropped,
    [steps, excluded],
  );

  const setIncluded = (ref: ItemRef, included: boolean) => {
    const key = itemKey(ref);
    setExcluded((before) => {
      const others = before.filter((item) => itemKey(item) !== key);
      return included ? others : [...others, ref];
    });
  };

  const choose = (key: string, choice: AssigneeChoice | undefined) => {
    setChoices((before) => {
      const next = new Map(before);
      if (choice === undefined) {
        next.delete(key);
      } else {
        next.set(key, choice);
      }
      return next;
    });
  };

  const reset = () => {
    setExcluded([]);
    setChoices(new Map());
  };

  return { excluded, choices, dropped, setIncluded, choose, reset };
}
