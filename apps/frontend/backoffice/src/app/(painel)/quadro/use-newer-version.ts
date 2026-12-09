import { useEffect, useState } from 'react';

import type { VersionSummary } from '@/shared/api/process-contract';
import type { ProcessRun } from '@/shared/process/run';
import { useProcessCatalog } from '@/shared/process/use-process-catalog';

import {
  newerVersion,
  processWithLaterVersion,
} from './model/process-versions';

const NO_VERSIONS: readonly VersionSummary[] = [];

export interface UseNewerVersionParams {
  /** Execução que segue a versão em que começou. */
  readonly run: Pick<ProcessRun, 'definitionId' | 'version'>;
}

/**
 * A última versão ativa do processo da execução, quando é mais nova que a dela. Lê as versões só quando o resumo diz
 * que há uma publicada depois da execução, porque o resumo não diz se ela está ativa. É um aviso: sem o catálogo ou
 * com a leitura das versões falha, não mostra nada.
 */
export function useNewerVersion({
  run,
}: Readonly<UseNewerVersionParams>): number | undefined {
  const { processes, loaded, source } = useProcessCatalog();
  const later = loaded
    ? processWithLaterVersion({ processes, run })
    : undefined;
  const laterId = later?.id;
  const laterVersion = later?.lastVersion;
  const [versions, setVersions] = useState(NO_VERSIONS);

  useEffect(() => {
    setVersions(NO_VERSIONS);
    if (laterId === undefined || laterVersion === null || source === null) {
      return;
    }
    let current = true;
    void source.api
      .listVersions({ workspaceId: source.workspaceId, processId: laterId })
      .then((result) => {
        if (current && result.ok) {
          setVersions(result.value);
        }
      });
    return () => {
      current = false;
    };
  }, [laterId, laterVersion, source]);

  return newerVersion({ versions, run });
}
