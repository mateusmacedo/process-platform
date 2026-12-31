import { useEffect, useState } from 'react';

import { useSession } from '@/core/session/session-context';
import type { ApiError } from '@/shared/api/api-result';
import type { AssistanceApi } from '@/shared/api/assistance-api';
import type { SuggestionData } from '@/shared/api/assistance-contract';
import { isAssistanceDisabled } from '@/shared/api/assistance-errors';

import {
  type GuardedRequest,
  readRequestGuard,
  removeRequestGuard,
} from './request-guard';

export interface ResumedRequest extends GuardedRequest {
  readonly suggestionId: string;
}

export interface ResumableDescriptionParams {
  readonly api: AssistanceApi;
  /** Ausentes enquanto a tela não tem o processo aberto. */
  readonly workspaceId: string | undefined;
  readonly processId: string | undefined;
}

/** Diz se o pedido ainda tem o que mostrar: em andamento ou com a proposta pronta. */
function isResumable({ status }: SuggestionData): boolean {
  return status === 'pending' || status === 'ready';
}

function isGone(error: ApiError): boolean {
  return error.kind === 'not-found' || isAssistanceDisabled(error);
}

/**
 * O pedido que esta pessoa deixou aberto neste rascunho.
 *
 * WHY: o pedido guardado é lido direto, e não pela lista dos abertos: a lista não traz a proposta que ficou pronta
 * durante o recarregar e pode trazer pedidos de outras pessoas. Sem o id (a resposta do pedido se perdeu), não há o
 * que retomar.
 */
export function useResumableDescription({
  api,
  workspaceId,
  processId,
}: ResumableDescriptionParams) {
  const personId = useSession().user?.personId;
  const [request, setRequest] = useState<ResumedRequest | null>(null);

  useEffect(() => {
    setRequest(null);
    if (workspaceId === undefined || processId === undefined) {
      return;
    }
    const owner = { workspaceId, processId, personId };
    const guard = readRequestGuard(owner);
    if (guard === null) {
      return;
    }
    const { suggestionId } = guard;
    if (suggestionId === undefined) {
      removeRequestGuard(owner);
      return;
    }
    let abandoned = false;
    const reading = { workspaceId, suggestionId, afterPart: 0 };
    void api.readSuggestion(reading).then((result) => {
      if (abandoned) {
        return;
      }
      const gone = result.ok
        ? !isResumable(result.value)
        : isGone(result.error);
      if (gone) {
        removeRequestGuard(owner);
        return;
      }
      setRequest({ ...guard, suggestionId });
    });
    return () => {
      abandoned = true;
    };
  }, [api, workspaceId, processId, personId]);

  return { request, dismiss: () => setRequest(null) };
}
