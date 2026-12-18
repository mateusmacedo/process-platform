'use client';

import { useCallback, useEffect, useState } from 'react';

import type { ApiError } from '@/shared/api/api-result';
import type {
  AutomationData,
  AutomationTemplateData,
} from '@/shared/api/automation-contract';
import type { BoardDetails } from '@/shared/api/board-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';

export interface AutomationsLoaded {
  readonly kind: 'ready';
  readonly board: BoardDetails;
  readonly automations: readonly AutomationData[];
  readonly templates: readonly AutomationTemplateData[];
}

export type AutomationsState =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | AutomationsLoaded;

export interface UseAutomations {
  readonly state: AutomationsState;
  readonly reload: () => void;
}

interface AutomationsSource {
  readonly workspaceId: string;
  readonly boardId: string;
}

function messageOf(error: ApiError): string {
  return boardErrorMessage(error);
}

/**
 * As automações do quadro, o quadro com as colunas, as etiquetas e os tipos que o editor oferece, e os modelos
 * pré-definidos. As três leituras saem juntas: uma falha mostra o erro da tela, sem a lista pela metade.
 */
export function useAutomations(source: AutomationsSource): UseAutomations {
  const { board: boardApi, automations: api } = usePanelApi();
  const { workspaceId, boardId } = source;
  const [state, setState] = useState<AutomationsState>({ kind: 'loading' });
  const [version, setVersion] = useState(0);

  // biome-ignore lint/correctness/useExhaustiveDependencies: `version` só pede a releitura
  useEffect(() => {
    let current = true;
    const load = async () => {
      const [board, list, templates] = await Promise.all([
        boardApi.viewBoard({ workspaceId, boardId }),
        api.listAutomations({ workspaceId, boardId }),
        api.listTemplates({ workspaceId }),
      ]);
      if (!current) {
        return;
      }
      if (!board.ok) {
        setState({ kind: 'failed', message: messageOf(board.error) });
        return;
      }
      if (!list.ok) {
        setState({ kind: 'failed', message: messageOf(list.error) });
        return;
      }
      if (!templates.ok) {
        setState({ kind: 'failed', message: messageOf(templates.error) });
        return;
      }
      setState({
        kind: 'ready',
        board: board.value,
        automations: list.value,
        templates: templates.value,
      });
    };
    void load();
    return () => {
      current = false;
    };
  }, [api, boardApi, workspaceId, boardId, version]);

  const reload = useCallback(() => {
    setState({ kind: 'loading' });
    setVersion((value) => value + 1);
  }, []);

  return { state, reload };
}
