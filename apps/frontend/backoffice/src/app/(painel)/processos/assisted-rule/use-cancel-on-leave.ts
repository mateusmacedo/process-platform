import { useEffect, useRef } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';
import { createIntentKeys } from '@/shared/hooks/use-intent-key';

export interface CancelOnLeaveParams {
  readonly workspaceId: string;
  readonly suggestionId: string | null;
  readonly working: boolean;
}

/** Quem troca de elemento ou fecha a caixa com o pedido em curso não o espera mais. */
export function useCancelOnLeave(params: CancelOnLeaveParams): void {
  const api = usePanelApi().assistance;
  const latest = useRef(params);
  latest.current = params;

  useEffect(
    () => () => {
      const { workspaceId, suggestionId, working } = latest.current;
      if (working && suggestionId !== null) {
        void api.cancelSuggestion({
          workspaceId,
          suggestionId,
          idempotencyKey: createIntentKeys().current(['cancel', suggestionId]),
        });
      }
    },
    [api],
  );
}
