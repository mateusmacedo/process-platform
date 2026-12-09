import { useCallback, useEffect, useMemo, useRef, useState } from 'react';

import { useOptionalSession } from '@/core/session/session-context';
import { type ApiResult, succeeded } from '@/shared/api/api-result';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { ProcessApi } from '@/shared/api/process-api';
import type { ProcessSummary } from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';

/** Por que o catálogo não pode ser lido, sem nenhuma chamada: falta um espaço de trabalho ativo. */
export type CatalogUnavailable = 'no-workspace';

/** Por que a última leitura do catálogo não deu certo. */
export interface CatalogLoadFailure {
  /** Motivo em PT-BR, pronto para a tela. */
  readonly message: string;
}

export type CatalogScope = 'live' | 'all';

export interface ProcessCatalogOptions {
  /** `live` lê só os processos em uso; `all` lê também os arquivados. Sem ele, `live`. */
  readonly scope?: CatalogScope;
}

interface CatalogState {
  readonly processes: readonly ProcessSummary[];
  readonly archived: readonly ProcessSummary[];
  readonly loaded: boolean;
  readonly loading: boolean;
  readonly loadFailure: CatalogLoadFailure | null;
}

/** O catálogo de processos do espaço de trabalho ativo, lido do serviço `process`. */
export interface ProcessCatalogAccess extends CatalogState {
  readonly unavailable: CatalogUnavailable | null;
  /** A API de processos e o espaço ativo, quando há espaço: é por eles que as telas fazem as mudanças. */
  readonly source: {
    readonly api: ProcessApi;
    readonly workspaceId: string;
  } | null;
  /** Lê de novo, com a tela mostrando a espera e a falha: a nova tentativa de uma leitura que falhou. */
  readonly reload: () => Promise<void>;
  /** Releitura em silêncio, depois de uma mudança ou ao voltar o foco: a falha dela não vira aviso. */
  readonly refresh: () => Promise<boolean>;
}

const EMPTY: CatalogState = {
  processes: [],
  archived: [],
  loaded: false,
  loading: false,
  loadFailure: null,
};

/** WHY: um limite para a leitura não girar sem fim se o serviço devolver sempre um cursor novo. */
const MAX_PAGES = 100;

interface ReadParams {
  readonly api: ProcessApi;
  readonly workspaceId: string;
  readonly archived: boolean;
}

async function readAll(
  params: ReadParams,
): Promise<ApiResult<readonly ProcessSummary[]>> {
  const { api, workspaceId, archived } = params;
  const all: ProcessSummary[] = [];
  let cursor: string | undefined;
  for (let page = 0; page < MAX_PAGES; page += 1) {
    const result = await api.listProcesses({ workspaceId, archived, cursor });
    if (!result.ok) {
      return result;
    }
    all.push(...result.value.items);
    if (result.value.nextCursor === null) {
      break;
    }
    cursor = result.value.nextCursor;
  }
  return succeeded(all);
}

function unavailableOf(
  workspaceId: string | undefined,
): CatalogUnavailable | null {
  return workspaceId === undefined ? 'no-workspace' : null;
}

/**
 * Catálogo de processos do espaço ativo. A leitura acontece depois de montar, para a primeira renderização ser igual à
 * do servidor, e recomeça quando o espaço troca. Falha de leitura vira estado (`loadFailure`), nunca exceção. A resposta
 * de uma leitura que já foi superada por outra é descartada. O `source` só muda com a API ou o espaço, para quem o usa
 * como gatilho não recomeçar a cada leitura. NOTE: o Next mantém a rota anterior montada e escondida,
 * sem os efeitos; por isso a leitura roda de novo quando ela volta a aparecer, e lê o que outra rota mudou nesse intervalo.
 */
export function useProcessCatalog(
  options?: ProcessCatalogOptions,
): ProcessCatalogAccess {
  const scope = options?.scope ?? 'live';
  const api = usePanelApi().processes;
  const workspaceId = useOptionalSession()?.activeWorkspace?.id;
  const unavailable = unavailableOf(workspaceId);
  const [state, setState] = useState<CatalogState>(EMPTY);
  const latest = useRef(0);

  const read = useCallback(
    async (silent: boolean): Promise<boolean> => {
      latest.current += 1;
      const request = latest.current;
      if (workspaceId === undefined) {
        setState(EMPTY);
        return false;
      }
      if (!silent) {
        setState((previous) => ({ ...previous, loading: true }));
      }
      const [live, archived] = await Promise.all([
        readAll({ api, workspaceId, archived: false }),
        scope === 'all'
          ? readAll({ api, workspaceId, archived: true })
          : Promise.resolve(succeeded<readonly ProcessSummary[]>([])),
      ]);
      if (request !== latest.current) {
        return false;
      }
      const failure = !live.ok ? live : archived;
      if (!failure.ok) {
        const loadFailure = { message: processErrorMessage(failure.error) };
        if (!silent) {
          setState((previous) => ({
            ...previous,
            loading: false,
            loadFailure,
          }));
        }
        return false;
      }
      if (!live.ok) {
        return false;
      }
      setState({
        processes: live.value,
        archived: failure.value,
        loaded: true,
        loading: false,
        loadFailure: null,
      });
      return true;
    },
    [api, workspaceId, scope],
  );

  useEffect(() => {
    setState(EMPTY);
    void read(false);
  }, [read]);

  const reload = useCallback(async () => {
    await read(false);
  }, [read]);
  const refresh = useCallback(() => read(true), [read]);

  const source = useMemo(
    () => (workspaceId === undefined ? null : { api, workspaceId }),
    [api, workspaceId],
  );

  return useMemo(
    () => ({ ...state, unavailable, source, reload, refresh }),
    [state, unavailable, source, reload, refresh],
  );
}
