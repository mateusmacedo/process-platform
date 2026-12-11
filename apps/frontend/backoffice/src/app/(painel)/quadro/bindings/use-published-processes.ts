import { useCallback, useEffect, useMemo, useState } from 'react';

import type { ProcessApi } from '@/shared/api/process-api';
import type {
  ProcessSummary,
  VersionSummary,
} from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';
import { useProcessCatalog } from '@/shared/process/use-process-catalog';

import type { PublishedProcess } from './published-processes';

/** Os processos publicados do workspace, ou por que ainda não se sabe. */
export type PublishedReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'failed'; readonly message: string }
  | {
      readonly kind: 'ready';
      readonly processes: readonly PublishedProcess[];
    };

export interface PublishedProcessesState {
  readonly reading: PublishedReading;
  /** Lê de novo o catálogo e as versões, depois de uma falha. */
  readonly retry: () => void;
}

const LOADING: PublishedReading = { kind: 'loading' };

interface ReadVersionsParams {
  readonly api: ProcessApi;
  readonly workspaceId: string;
  readonly processes: readonly ProcessSummary[];
}

function newestFirst(versions: readonly VersionSummary[]): VersionSummary[] {
  return [...versions].sort((left, right) => right.number - left.number);
}

/**
 * Lê as versões de cada processo já publicado. Uma leitura que falha recusa a lista inteira: omitir o processo faria
 * a tela dizer que ele não tem versão publicada.
 */
async function readPublished(
  params: ReadVersionsParams,
): Promise<PublishedReading> {
  const { api, workspaceId, processes } = params;
  const published = processes.filter((process) => process.lastVersion !== null);
  const readings = await Promise.all(
    published.map((process) =>
      api.listVersions({ workspaceId, processId: process.id }),
    ),
  );
  const result: PublishedProcess[] = [];
  for (const [position, reading] of readings.entries()) {
    if (!reading.ok) {
      return { kind: 'failed', message: processErrorMessage(reading.error) };
    }
    const process = published[position];
    result.push({
      id: process.id,
      name: process.name,
      versions: newestFirst(reading.value),
    });
  }
  return { kind: 'ready', processes: result };
}

/** Os processos publicados do workspace ativo, cada um com as versões, para a escolha do vínculo. */
export function usePublishedProcesses(): PublishedProcessesState {
  const catalog = useProcessCatalog();
  const { loaded, loadFailure, processes, source, reload } = catalog;
  const [reading, setReading] = useState<PublishedReading>(LOADING);
  const [attempt, setAttempt] = useState(0);
  const request = useMemo(
    () => ({ processes, source, attempt }),
    [processes, source, attempt],
  );

  useEffect(() => {
    if (!loaded || request.source === null) {
      return;
    }
    let current = true;
    setReading(LOADING);
    void readPublished({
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
  }, [loaded, request]);

  const retryVersions = useCallback(() => setAttempt((value) => value + 1), []);
  const retryCatalog = useCallback(() => void reload(), [reload]);

  if (source === null) {
    return {
      reading: { kind: 'ready', processes: [] },
      retry: retryVersions,
    };
  }
  if (!loaded && loadFailure) {
    return {
      reading: { kind: 'failed', message: loadFailure.message },
      retry: retryCatalog,
    };
  }
  return { reading: loaded ? reading : LOADING, retry: retryVersions };
}
