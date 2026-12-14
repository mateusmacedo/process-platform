import { useCallback, useEffect, useMemo, useState } from 'react';

import type { ApiError, ApiResult } from '@/shared/api/api-result';
import type { ConnectionApi } from '@/shared/api/connection-api';
import type { ConnectionData } from '@/shared/api/connection-contract';
import { connectionErrorMessage } from '@/shared/api/connection-errors';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { processErrorMessage } from '@/shared/api/process-errors';

import type { ActivityChoices, ChoiceReading } from './activity-choices';
import type { ProcessSource } from './use-process-versions';

/** WHY: um limite para a leitura não girar sem fim se o serviço devolver sempre um cursor novo. */
const MAX_CONNECTION_PAGES = 20;

interface ConnectionsParams {
  readonly api: ConnectionApi;
  readonly workspaceId: string;
}

/** Todas as conexões do espaço, página por página. */
async function readAllConnections(
  params: ConnectionsParams,
): Promise<ApiResult<readonly ConnectionData[]>> {
  const { api, workspaceId } = params;
  const all: ConnectionData[] = [];
  let cursor: string | undefined;
  for (let page = 0; page < MAX_CONNECTION_PAGES; page += 1) {
    const result = await api.listConnections({ workspaceId, cursor });
    if (!result.ok) {
      return result;
    }
    all.push(...result.value.items);
    if (result.value.nextCursor === null) {
      break;
    }
    cursor = result.value.nextCursor;
  }
  return { ok: true, value: all };
}

/** De onde vem uma leitura e como a falha dela vira texto de tela. */
interface ReadingSource<T> {
  readonly load: () => Promise<ApiResult<T>>;
  readonly messageOf: (error: ApiError) => string;
}

const LOADING = { kind: 'loading' } as const;

/** Lê uma vez por fonte, e de novo a pedido quando a leitura falha; sem fonte, fica em leitura. */
function useServiceReading<T>(
  source: ReadingSource<T> | null,
): ChoiceReading<T> {
  const [reading, setReading] = useState<ChoiceReading<T>>(LOADING);
  const [attempt, setAttempt] = useState(0);
  const retry = useCallback(() => setAttempt((value) => value + 1), []);
  const request = useMemo(() => ({ source, attempt }), [source, attempt]);

  useEffect(() => {
    const { source: from } = request;
    if (from === null) {
      return;
    }
    let current = true;
    setReading(LOADING);
    void from.load().then((result) => {
      if (!current) {
        return;
      }
      setReading(
        result.ok
          ? { kind: 'ready', value: result.value }
          : { kind: 'failed', message: from.messageOf(result.error), retry },
      );
    });
    return () => {
      current = false;
    };
  }, [request, retry]);

  return reading;
}

/**
 * Lê, uma vez por espaço de trabalho, o catálogo de atividades (no `process`) e as conexões do espaço, que os blocos de
 * tarefa automatizada e de envio de mensagem escolhem. As duas leituras correm em paralelo e falham cada uma por si.
 */
export function useActivityChoices(
  source: ProcessSource | null,
): ActivityChoices {
  const { connections: connectionApi } = usePanelApi();
  const activitySource = useMemo(
    () =>
      source === null
        ? null
        : {
            load: () =>
              source.api.listActivityTypes({ workspaceId: source.workspaceId }),
            messageOf: processErrorMessage,
          },
    [source],
  );
  const connectionSource = useMemo(
    () =>
      source === null
        ? null
        : {
            load: () =>
              readAllConnections({
                api: connectionApi,
                workspaceId: source.workspaceId,
              }),
            messageOf: connectionErrorMessage,
          },
    [source, connectionApi],
  );
  const activities = useServiceReading(activitySource);
  const connections = useServiceReading(connectionSource);
  return useMemo(
    () => ({ activities, connections }),
    [activities, connections],
  );
}
