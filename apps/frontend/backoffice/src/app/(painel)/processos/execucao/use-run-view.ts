import { useCallback, useEffect, useState } from 'react';

import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { PanelApi } from '@/shared/api/panel-api';
import { usePanelApi } from '@/shared/api/panel-api-context';
import { processErrorMessage } from '@/shared/api/process-errors';
import type { RunData, TimelineEntry } from '@/shared/api/run-contract';
import { isRunMissing, runErrorMessage } from '@/shared/api/run-errors';
import { useReloadOnFocus } from '@/shared/hooks/use-reload-on-focus';

/** A execução com o desenho da versão dela e a linha do tempo lida. */
export interface RunView {
  readonly run: RunData;
  /** O desenho da versão em que a execução roda, no texto em que o editor o publica. */
  readonly documentText: string;
  /** Do fato mais recente ao mais antigo. */
  readonly timeline: readonly TimelineEntry[];
}

/** Onde está a leitura do diagrama: lendo, sem a execução, com falha ou pronta. */
export type RunViewReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'missing' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly view: RunView };

export interface RunViewState {
  readonly reading: RunViewReading;
  /** Lê de novo sem tirar a tela; depois de uma falha, mostra o carregamento. */
  readonly reload: () => void;
}

/**
 * WHY: a linha do tempo vem 20 fatos por página; 10 páginas cobrem uma execução comum, e o diagrama de uma execução
 * mais longa marca só o que essas páginas trazem.
 */
const MAX_TIMELINE_PAGES = 10;

interface ReadParams {
  readonly api: PanelApi;
  readonly workspaceId: string;
  readonly runId: string;
}

async function readTimeline(
  params: ReadParams,
): Promise<ApiResult<TimelineEntry[]>> {
  const { api, workspaceId, runId } = params;
  const entries: TimelineEntry[] = [];
  let cursor: string | undefined;
  for (let page = 0; page < MAX_TIMELINE_PAGES; page += 1) {
    const result = await api.runs.listTimeline({ workspaceId, runId, cursor });
    if (!result.ok) {
      return result;
    }
    entries.push(...result.value.items);
    if (result.value.nextCursor === null) {
      break;
    }
    cursor = result.value.nextCursor;
  }
  return succeeded(entries);
}

async function readView(params: ReadParams): Promise<RunViewReading> {
  const { api, workspaceId, runId } = params;
  const read = await api.runs.viewRun({ workspaceId, runId });
  if (!read.ok) {
    return isRunMissing(read.error)
      ? { kind: 'missing' }
      : { kind: 'failed', message: runErrorMessage(read.error) };
  }
  const run = read.value;
  const version = await api.processes.readVersion({
    workspaceId,
    processId: run.processId,
    version: run.processVersion,
  });
  if (!version.ok) {
    return { kind: 'failed', message: processErrorMessage(version.error) };
  }
  const timeline = await readTimeline(params);
  if (!timeline.ok) {
    return { kind: 'failed', message: runErrorMessage(timeline.error) };
  }
  const documentText = JSON.stringify(version.value.document);
  return {
    kind: 'ready',
    view: { run, documentText, timeline: timeline.value },
  };
}

export interface UseRunViewParams {
  readonly workspaceId: string;
  readonly runId: string;
}

/**
 * A execução do endereço, lida do `run`, com o desenho da versão dela (do `process`) e a linha do tempo, relida ao
 * voltar para a aba e depois de cada pedido.
 */
export function useRunView(params: UseRunViewParams): RunViewState {
  const { workspaceId, runId } = params;
  const api = usePanelApi();
  const [reading, setReading] = useState<RunViewReading>({ kind: 'loading' });

  const read = useCallback(async () => {
    const next = await readView({ api, workspaceId, runId });
    setReading((previous) =>
      next.kind === 'failed' && previous.kind === 'ready' ? previous : next,
    );
  }, [api, workspaceId, runId]);

  useEffect(() => {
    void read();
  }, [read]);

  useReloadOnFocus({
    reload: () => void read(),
    enabled: reading.kind === 'ready',
  });

  return {
    reading,
    reload: () => {
      if (reading.kind === 'failed') {
        setReading({ kind: 'loading' });
      }
      void read();
    },
  };
}
