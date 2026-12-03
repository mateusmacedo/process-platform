'use client';

import { useCallback, useEffect, useRef, useState } from 'react';

import { type AccessApi, accessErrorMessage } from '@/shared/api/access-api';
import type { WorkspacesPage } from '@/shared/api/access-contract';

import type { AccessLoad } from '../use-access-load';

/**
 * `state` traz os espaços de todas as páginas já carregadas e o cursor da próxima; `moreFailure` é a falha ao
 * carregar a página seguinte, sem tirar da tela o que já estava nela.
 */
export interface WorkspaceListControl {
  readonly state: AccessLoad<WorkspacesPage>;
  readonly busy: boolean;
  readonly moreFailure: string | null;
  readonly reload: () => void;
  readonly loadMore: () => void;
}

/**
 * A lista de espaços de trabalho, uma página por vez, acumulando as páginas na tela. `reload` volta à primeira
 * página e mantém a tela como está até a resposta chegar.
 *
 * NOTE: como em `useAccessLoad`, só a resposta da leitura mais recente vale: recarregar descarta a página seguinte
 * que ainda estava a caminho, e "carregar mais" fica bloqueado (`busy`) enquanto a primeira página é relida.
 */
export function useWorkspaceList(api: AccessApi): WorkspaceListControl {
  const [state, setState] = useState<AccessLoad<WorkspacesPage>>({
    status: 'loading',
  });
  const [busy, setBusy] = useState(true);
  const [moreFailure, setMoreFailure] = useState<string | null>(null);
  const latest = useRef(0);

  const reload = useCallback(() => {
    latest.current += 1;
    const reading = latest.current;
    setBusy(true);
    setMoreFailure(null);
    void api.workspaces().then((result) => {
      if (reading !== latest.current) {
        return;
      }
      setBusy(false);
      if (result.ok) {
        setState({ status: 'ready', value: result.value });
        return;
      }
      setState({ status: 'error', message: accessErrorMessage(result.error) });
    });
  }, [api]);

  useEffect(() => {
    reload();
    return () => {
      latest.current += 1;
    };
  }, [reload]);

  const loadMore = useCallback(() => {
    if (busy || state.status !== 'ready') {
      return;
    }
    const shown = state.value;
    const cursor = shown.nextCursor;
    if (cursor === null) {
      return;
    }
    latest.current += 1;
    const reading = latest.current;
    setBusy(true);
    setMoreFailure(null);
    void api.workspaces({ cursor }).then((result) => {
      if (reading !== latest.current) {
        return;
      }
      setBusy(false);
      if (!result.ok) {
        setMoreFailure(accessErrorMessage(result.error));
        return;
      }
      const items = [...shown.items, ...result.value.items];
      setState({
        status: 'ready',
        value: { items, nextCursor: result.value.nextCursor },
      });
    });
  }, [api, busy, state]);

  return { state, busy, moreFailure, reload, loadMore };
}
