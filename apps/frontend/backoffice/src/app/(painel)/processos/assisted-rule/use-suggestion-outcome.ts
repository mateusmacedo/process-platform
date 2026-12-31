import { useEffect, useState } from 'react';

import type {
  ProposedExample,
  UnguaranteedData,
} from '@/shared/api/assistance-contract';
import { usePanelApi } from '@/shared/api/panel-api-context';

export interface SuggestionOutcomeParams {
  readonly workspaceId: string;
  readonly suggestionId: string | null;
  readonly phase: string;
}

export interface SuggestionOutcome {
  readonly unguaranteedData: readonly UnguaranteedData[];
  /** Os casos que a proposta sugere testar. */
  readonly examples?: readonly ProposedExample[];
  /** O código da falha do pedido. */
  readonly failure?: string;
  /** O dado que a proposta citou e que não existe, na falha `unknown_data`. */
  readonly unknownData?: string;
}

interface ReadOutcome extends SuggestionOutcome {
  readonly suggestionId: string;
}

const NOTHING: SuggestionOutcome = { unguaranteedData: [] };

/**
 * O que o pedido encerrado diz além das partes: a falha e os dados sem garantia. `undefined` enquanto não foi lido.
 */
export function useSuggestionOutcome({
  workspaceId,
  suggestionId,
  phase,
}: SuggestionOutcomeParams): SuggestionOutcome | undefined {
  const api = usePanelApi().assistance;
  const [read, setRead] = useState<ReadOutcome | null>(null);
  const ended = phase === 'ready' || phase === 'failed';

  useEffect(() => {
    if (!ended || suggestionId === null) {
      return;
    }
    let current = true;
    const reading = { workspaceId, suggestionId, afterPart: 0 };
    void api.readSuggestion(reading).then((result) => {
      if (!current) {
        return;
      }
      const data = result.ok ? result.value : undefined;
      setRead({
        suggestionId,
        unguaranteedData: data?.proposal?.unguaranteedData ?? [],
        examples: data?.proposal?.examples,
        failure: data?.failure,
        unknownData: data?.unknownData,
      });
    });
    return () => {
      current = false;
    };
  }, [api, workspaceId, suggestionId, ended]);

  if (!ended) {
    return NOTHING;
  }
  return read?.suggestionId === suggestionId ? read : undefined;
}
