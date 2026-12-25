import { useCallback, useEffect, useRef, useState } from 'react';

import type { PanelApi } from '@/shared/api/panel-api';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { OperationInUse } from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';
import type { RealtimeStatus } from '@/shared/api/realtime-channel';
import type { RunData, TimelineEntry } from '@/shared/api/run-contract';
import { isRunMissing, runErrorMessage } from '@/shared/api/run-errors';
import { useRealtime } from '@/shared/hooks/use-realtime';
import { useReloadOnFocus } from '@/shared/hooks/use-reload-on-focus';
import { readTimelinePages } from '@/shared/process/read-timeline-pages';

/** A execução com o desenho da versão dela e a linha do tempo lida. */
export interface RunView {
  readonly run: RunData;
  /** O desenho da versão em que a execução roda, no texto em que o editor o publica. */
  readonly documentText: string;
  /** As operações de serviço que valem nos blocos dessa versão. */
  readonly operations: readonly OperationInUse[];
  /** Do fato mais recente ao mais antigo. */
  readonly timeline: readonly TimelineEntry[];
  /** O cursor da página seguinte, mais antiga; `null` quando a linha do tempo já veio inteira. */
  readonly timelineCursor: string | null;
  /** Quantas páginas da linha do tempo estão na tela. */
  readonly timelinePages: number;
}

/** Onde está a leitura do diagrama: lendo, sem a execução, com falha ou pronta. */
export type RunViewReading =
  | { readonly kind: 'loading' }
  | { readonly kind: 'missing' }
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'ready'; readonly view: RunView };

interface OlderState {
  readonly loading: boolean;
  /** O motivo da falha; a tela oferece a nova tentativa e mantém o que já leu. */
  readonly error: string | null;
}

const NOT_LOADING_OLDER: OlderState = { loading: false, error: null };

/** A leitura da página seguinte, mais antiga, da linha do tempo. */
export interface OlderTimeline extends OlderState {
  readonly load: () => void;
}

export interface RunViewState {
  readonly reading: RunViewReading;
  /** Lê de novo sem tirar a tela; depois de uma falha, mostra o carregamento. */
  readonly reload: () => void;
  readonly older: OlderTimeline;
  /** A conexão de tempo real; a tela mostra o "Reconectando…". */
  readonly realtime: RealtimeStatus;
}

interface ReadParams {
  readonly api: PanelApi;
  readonly workspaceId: string;
  readonly runId: string;
  /** Quantas páginas da linha do tempo ler: uma na primeira leitura, as que a tela mostra na releitura. */
  readonly timelinePages: number;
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
  const timeline = await readTimelinePages({
    api: api.runs,
    workspaceId,
    runId,
    pages: params.timelinePages,
  });
  if (!timeline.ok) {
    return { kind: 'failed', message: runErrorMessage(timeline.error) };
  }
  const documentText = JSON.stringify(version.value.document);
  return {
    kind: 'ready',
    view: {
      run,
      documentText,
      operations: version.value.operations,
      timeline: timeline.value.items,
      timelineCursor: timeline.value.nextCursor,
      timelinePages: timeline.value.pages,
    },
  };
}

interface OlderPage {
  readonly items: readonly TimelineEntry[];
  readonly nextCursor: string | null;
}

function withOlderPage(
  reading: RunViewReading,
  page: OlderPage,
): RunViewReading {
  if (reading.kind !== 'ready') {
    return reading;
  }
  const { view } = reading;
  return {
    kind: 'ready',
    view: {
      ...view,
      timeline: [...view.timeline, ...page.items],
      timelineCursor: page.nextCursor,
      timelinePages: view.timelinePages + 1,
    },
  };
}

export interface UseRunViewParams {
  readonly workspaceId: string;
  readonly runId: string;
}

/**
 * A execução do endereço, lida do `run`, com o desenho da versão dela (do `process`) e a primeira página da linha do
 * tempo; a página mais antiga vem quando a pessoa pede. Relida quando o servidor avisa, ao voltar para a aba e depois de
 * cada pedido, com as páginas da linha do tempo que a tela já mostrava.
 */
export function useRunView(params: UseRunViewParams): RunViewState {
  const { workspaceId, runId } = params;
  const api = usePanelApi();
  const [reading, setReading] = useState<RunViewReading>({ kind: 'loading' });
  const [older, setOlder] = useState<OlderState>(NOT_LOADING_OLDER);
  const shownPages = useRef(1);
  const latestRequest = useRef(0);

  const read = useCallback(async () => {
    latestRequest.current += 1;
    const request = latestRequest.current;
    const next = await readView({
      api,
      workspaceId,
      runId,
      timelinePages: shownPages.current,
    });
    if (request !== latestRequest.current) {
      return;
    }
    if (next.kind === 'ready') {
      shownPages.current = next.view.timelinePages;
    }
    setReading((previous) =>
      next.kind === 'failed' && previous.kind === 'ready' ? previous : next,
    );
  }, [api, workspaceId, runId]);

  useEffect(() => {
    shownPages.current = 1;
    void read();
  }, [read]);

  useReloadOnFocus({
    reload: () => void read(),
    enabled: reading.kind === 'ready',
  });

  const realtime = useRealtime({
    workspaceId,
    resources: [`run:${runId}`],
    enabled: reading.kind === 'ready',
    onChange: () => void read(),
    onResync: () => void read(),
  });

  function loadOlder() {
    if (reading.kind !== 'ready' || older.loading) {
      return;
    }
    const { timelineCursor } = reading.view;
    if (timelineCursor === null) {
      return;
    }
    const request = latestRequest.current;
    setOlder({ loading: true, error: null });
    void api.runs
      .listTimeline({ workspaceId, runId, cursor: timelineCursor })
      .then((result) => {
        if (request !== latestRequest.current) {
          setOlder(NOT_LOADING_OLDER);
          return;
        }
        if (!result.ok) {
          setOlder({ loading: false, error: runErrorMessage(result.error) });
          return;
        }
        shownPages.current += 1;
        setOlder(NOT_LOADING_OLDER);
        setReading((previous) => withOlderPage(previous, result.value));
      });
  }

  return {
    reading,
    reload: () => {
      if (reading.kind === 'failed') {
        setReading({ kind: 'loading' });
      }
      void read();
    },
    older: { ...older, load: loadOlder },
    realtime,
  };
}
