import { useCallback, useEffect, useMemo, useRef, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { createAccessApi } from '@/shared/api/access-api';
import { PANEL_API_OFF_MESSAGE, type PanelApi } from '@/shared/api/panel-api';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { useReloadOnFocus } from '@/shared/hooks/use-reload-on-focus';
import { createHttpBoardsSource } from '@/shared/process/board-runs-http';
import type {
  BoardsReading,
  BoardsSource,
  CollectBoards,
} from '@/shared/process/board-runs-source';

/** O que a tela sabe da leitura dos quadros. */
export type BoardsState<L> =
  /** A leitura ainda não terminou: primeira renderização, igual à do servidor, ou nova tentativa. */
  { readonly kind: 'pending' } | BoardsReading<L>;

export interface BoardsAccess<L> {
  readonly reading: BoardsState<L>;
  /** Lê de novo, trocando a tela pelo carregamento: depois de uma falha ou de uma lista incompleta. */
  readonly retry: () => void;
  /** Ler de novo pode mudar a leitura; sem a API do painel, não pode, e a tela não oferece a nova tentativa. */
  readonly canRetry: boolean;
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

function failingSource<L>(message: string): BoardsSource<L> {
  return {
    load: async () => ({ kind: 'failed', message }),
  };
}

interface SourceParams<L> {
  readonly api: PanelApi | null;
  readonly workspaceId: string | undefined;
  readonly collect: CollectBoards<L>;
}

/** O serviço `board` no workspace ativo; sem a API, ou sem workspace ativo, a falha que diz o que falta. */
function sourceOf<L>(params: SourceParams<L>): BoardsSource<L> {
  const { api, workspaceId, collect } = params;
  if (api === null) {
    return failingSource(PANEL_API_OFF_MESSAGE);
  }
  if (!workspaceId) {
    return failingSource(NO_WORKSPACE_MESSAGE);
  }
  return createHttpBoardsSource({
    api: { board: api.board, cards: api.cards, people: WORKSPACE_PEOPLE },
    workspaceId,
    collect,
  });
}

interface FocusReloadParams<L extends { readonly kind: 'loaded' }> {
  readonly api: PanelApi | null;
  readonly reading: BoardsState<L>;
}

// NOTE: sem a API, não há quadro para reler. Com uma leitura a caminho, a volta do foco não pede outra: a
// silenciosa que falhasse deixaria a tela no carregamento para sempre.
function reloadsOnFocus<L extends { readonly kind: 'loaded' }>(
  params: FocusReloadParams<L>,
): boolean {
  const { api, reading } = params;
  return api !== null && reading.kind !== 'pending';
}

/**
 * O que `collect` junta de todos os quadros. Os quadros vêm do serviço `board`, pela API do painel, no workspace
 * ativo, e são relidos quando a pessoa volta para a aba ou troca de workspace; sem a API, a leitura falha com
 * `PANEL_API_OFF_MESSAGE`, porque o quadro só existe no serviço. A leitura acontece depois de montar, no navegador,
 * para a rota continuar estática. `collect` precisa ser sempre a mesma função, porque trocá-la refaz a leitura.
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
    enabled: reloadsOnFocus({ api, reading }),
  });

  return {
    reading,
    retry: () => {
      void load({ silent: false });
    },
    canRetry: api !== null,
  };
}
