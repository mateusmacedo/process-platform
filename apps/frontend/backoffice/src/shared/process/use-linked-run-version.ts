import { useEffect, useState } from 'react';

import { usePanelApi } from '@/shared/api/panel-api-context';

/** A versão do processo em que roda a execução ligada (de origem ou de destino da migração); `null` enquanto lê ou sem leitura. */
export interface LinkedRunVersions {
  readonly from: number | null;
  readonly to: number | null;
}

export interface UseLinkedRunVersionsParams {
  readonly workspaceId: string;
  /** A execução de origem da migração, quando a execução mostrada veio de uma. */
  readonly migratedFrom: string | null;
  /** A execução de destino da migração, quando a execução mostrada foi migrada. */
  readonly migratedTo: string | null;
}

interface VersionRead {
  readonly runId: string;
  readonly version: number | null;
}

/**
 * WHY: a leitura que falha ou ainda não chegou vira `null`, e a tela cai no texto sem o número da versão. O vínculo
 * entre as duas execuções nunca depende desta leitura, então ela não segura a tela nem mostra erro.
 */
function useVersionOfRun(
  workspaceId: string,
  runId: string | null,
): number | null {
  const api = usePanelApi();
  const [read, setRead] = useState<VersionRead | null>(null);

  useEffect(() => {
    if (runId === null) {
      return undefined;
    }
    let current = true;
    void api.runs.viewRun({ workspaceId, runId }).then((result) => {
      if (current) {
        setRead({
          runId,
          version: result.ok ? result.value.processVersion : null,
        });
      }
    });
    return () => {
      current = false;
    };
  }, [api, workspaceId, runId]);

  return read !== null && read.runId === runId ? read.version : null;
}

/** A versão de origem e a de destino da migração, lidas das execuções ligadas. */
export function useLinkedRunVersions(
  params: UseLinkedRunVersionsParams,
): LinkedRunVersions {
  const { workspaceId, migratedFrom, migratedTo } = params;
  return {
    from: useVersionOfRun(workspaceId, migratedFrom),
    to: useVersionOfRun(workspaceId, migratedTo),
  };
}
