import { useEffect, useEffectEvent } from 'react';

import { useSession } from '@/core/session/session-context';

import type { DescriptionSession } from './description-session';
import {
  type GuardedRequest,
  readRequestGuard,
  removeRequestGuard,
  writeRequestGuard,
} from './request-guard';
import type { ResumedRequest } from './use-resumable-description';

export interface GuardedRequestParams {
  readonly session: DescriptionSession;
  readonly suggestionId: string | null;
  readonly onResume: (request: ResumedRequest) => void;
}

/** Guarda na aba o pedido em curso e, ao abrir a tela de novo, o retoma. */
export function useGuardedRequest({
  session,
  suggestionId,
  onResume,
}: GuardedRequestParams) {
  const owner = {
    workspaceId: session.workspaceId,
    processId: session.processId,
    personId: useSession().user?.personId,
  };

  const keepSuggestionId = useEffectEvent((id: string) => {
    const guard = readRequestGuard(owner);
    if (guard !== null) {
      writeRequestGuard({ owner, request: { ...guard, suggestionId: id } });
    }
  });
  useEffect(() => {
    if (suggestionId !== null) {
      keepSuggestionId(suggestionId);
    }
  }, [suggestionId]);

  const resumeOnOpen = useEffectEvent(() => {
    if (session.resume !== undefined) {
      onResume(session.resume);
    }
  });
  useEffect(() => {
    resumeOnOpen();
  }, []);

  return {
    keep: (request: GuardedRequest) => writeRequestGuard({ owner, request }),
    drop: () => removeRequestGuard(owner),
  };
}
