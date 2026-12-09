import { useCallback, useEffect, useMemo, useState } from 'react';
import type { ProcessApi } from '@/shared/api/process-api';
import type {
  ProcessSummary,
  VersionSummary,
} from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';
import type { ProcessCatalogAccess } from '@/shared/process/use-process-catalog';
import {
  publishedProcesses,
  type StartableProcess,
  startableProcesses,
} from './model/process-versions';

/** Os processos que um card pode seguir, ou por que ainda não se sabe: a leitura das versões corre ou falhou. */
export type StartableReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | {
      readonly kind: 'ready';
      readonly processes: readonly StartableProcess[];
    };

export interface StartableProcessesParams {
  readonly processes: readonly ProcessSummary[];
  /** A API de processos e o espaço ativo, de onde as versões são lidas. */
  readonly source: NonNullable<ProcessCatalogAccess['source']>;
}

export interface StartableProcessesState {
  readonly reading: StartableReading;
  /** Lê as versões de novo, depois de uma falha. */
  readonly retry: () => void;
}

const LOADING: StartableReading = { kind: 'loading' };

interface ReadStartableParams {
  readonly api: ProcessApi;
  readonly workspaceId: string;
  readonly processes: readonly ProcessSummary[];
}

/**
 * Lê as versões de cada processo publicado, porque o resumo só diz qual é a última (que pode estar desativada) e não
 * se ela está ativa. Uma leitura que falha recusa a lista inteira: omitir o processo faria o catálogo parecer vazio.
 */
async function readStartable(
  params: ReadStartableParams,
): Promise<StartableReading> {
  const { api, workspaceId, processes } = params;
  const published = publishedProcesses(processes);
  const readings = await Promise.all(
    published.map((process) =>
      api.listVersions({ workspaceId, processId: process.id }),
    ),
  );
  const versions = new Map<string, readonly VersionSummary[]>();
  for (const [position, reading] of readings.entries()) {
    if (!reading.ok) {
      return { kind: 'failed', message: processErrorMessage(reading.error) };
    }
    versions.set(published[position].id, reading.value);
  }
  return {
    kind: 'ready',
    processes: startableProcesses({ processes, versions }),
  };
}

/**
 * Os processos que um card pode começar a seguir, cada um na última versão ativa; a versão desativada não inicia. Lê
 * as versões de novo quando a lista de processos ou a nova tentativa pedem.
 */
export function useStartableProcesses(
  params: StartableProcessesParams,
): StartableProcessesState {
  const { processes, source } = params;
  const [reading, setReading] = useState<StartableReading>(LOADING);
  const [attempt, setAttempt] = useState(0);
  const request = useMemo(
    () => ({ processes, source, attempt }),
    [processes, source, attempt],
  );

  useEffect(() => {
    let current = true;
    setReading(LOADING);
    void readStartable({
      ...request.source,
      processes: request.processes,
    }).then((outcome) => {
      if (current) {
        setReading(outcome);
      }
    });
    return () => {
      current = false;
    };
  }, [request]);

  const retry = useCallback(() => setAttempt((value) => value + 1), []);
  return { reading, retry };
}
