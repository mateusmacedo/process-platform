import { useCallback, useEffect, useMemo, useRef, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { createAccessApi } from '@/shared/api/access-api';
import type { PanelApi } from '@/shared/api/panel-api';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { useReloadOnFocus } from '@/shared/hooks/use-reload-on-focus';
import { createHttpBoardsSource } from '@/shared/process/board-runs-http';
import {
  type BoardsReading,
  type BoardsSource,
  type CollectBoards,
  createBrowserBoardsSource,
} from '@/shared/process/board-runs-source';

/** O que a tela sabe da leitura dos quadros. */
export type BoardsState<L> =
  /** A leitura ainda não terminou: primeira renderização, igual à do servidor, ou nova tentativa. */
  { readonly kind: 'pending' } | BoardsReading<L>;

export interface BoardsAccess<L> {
  readonly reading: BoardsState<L>;
  /** Lê de novo, trocando a tela pelo carregamento: depois de uma falha ou de uma lista incompleta. */
  readonly retry: () => void;
}

const PENDING = { kind: 'pending' } as const;

/** A falha da leitura com a API ligada e nenhum espaço de trabalho ativo; é a mesma frase da tela do quadro. */
export const NO_WORKSPACE_MESSAGE =
  'Escolha um espaço de trabalho para ver os quadros.';

/** WHY: os membros do espaço dão o nome do responsável de cada card; vêm do `access` de verdade, pelo BFF. */
const WORKSPACE_PEOPLE = createAccessApi();

interface LoadParams {
  /** Releitura de quem já está vendo a lista: não troca a tela pelo carregamento nem pela falha. */
  readonly silent: boolean;
}

function noWorkspaceSource<L>(): BoardsSource<L> {
  return {
    load: async () => ({ kind: 'failed', message: NO_WORKSPACE_MESSAGE }),
  };
}

interface SourceParams<L> {
  readonly api: PanelApi | null;
  readonly workspaceId: string | undefined;
  readonly collect: CollectBoards<L>;
}

/** Sem a API, o navegador; com ela, o serviço `board` no workspace ativo, ou a falha quando nenhum está ativo. */
function sourceOf<L>(params: SourceParams<L>): BoardsSource<L> {
  const { api, workspaceId, collect } = params;
  if (api === null) {
    return createBrowserBoardsSource(collect);
  }
  if (!workspaceId) {
    return noWorkspaceSource();
  }
  return createHttpBoardsSource({
    api: { board: api.board, cards: api.cards, people: WORKSPACE_PEOPLE },
    workspaceId,
    collect,
  });
}

/**
 * O que `collect` junta de todos os quadros. Com a API do painel, os quadros vêm do serviço `board`, no workspace
 * ativo, e são relidos quando a pessoa volta para a aba ou troca de workspace; sem a API, vêm do que o quadro gravou
 * neste navegador. A leitura acontece depois de montar, no navegador, para a rota continuar estática. `collect`
 * precisa ser sempre a mesma função, porque trocá-la refaz a leitura.
 */
export function useBoardsReading<L extends { readonly kind: 'loaded' }>(
  collect: CollectBoards<L>,
): BoardsAccess<L> {
  const api = usePanelApi();
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  const source = useMemo(
    () => sourceOf({ api, workspaceId, collect }),
    [api, workspaceId, collect],
  );
  const [reading, setReading] = useState<BoardsState<L>>(PENDING);
  /** Número do pedido mais recente; a resposta de um pedido anterior é descartada. */
  const latestRequest = useRef(0);

  const load = useCallback(
    async (params: LoadParams) => {
      latestRequest.current += 1;
      const request = latestRequest.current;
      if (!params.silent) {
        setReading(PENDING);
      }
      const result = await source.load(new Date().toISOString());
      if (request !== latestRequest.current) {
        return;
      }
      if (params.silent && result.kind === 'failed') {
        return;
      }
      setReading(result);
    },
    [source],
  );

  useEffect(() => {
    // NOTE: o Next mantém a rota anterior montada e escondida, sem os efeitos. Este roda de novo quando ela volta a
    // aparecer, e é aqui que a lista alcança o que mudou no quadro enquanto ela estava escondida.
    void load({ silent: false });
  }, [load]);

  useReloadOnFocus({
    reload: () => {
      void load({ silent: true });
    },
    // NOTE: sem a API, o que o quadro grava fica neste navegador e a lista o lê ao abrir. Com uma leitura a caminho,
    // a volta do foco não pede outra: a silenciosa que falhasse deixaria a tela no carregamento para sempre.
    enabled: api !== null && reading.kind !== 'pending',
  });

  return {
    reading,
    retry: () => {
      void load({ silent: false });
    },
  };
}
