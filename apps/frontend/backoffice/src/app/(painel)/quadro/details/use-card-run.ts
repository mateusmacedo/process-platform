import { useCallback, useEffect, useRef, useState } from 'react';

import { type ApiResult, succeeded } from '@/shared/api/api-result';
import { usePanelApi } from '@/shared/api/panel-api-context';
import type { RunApi } from '@/shared/api/run-api';
import type { RunData, TimelineEntry } from '@/shared/api/run-contract';
import { isRunMissing, runErrorMessage } from '@/shared/api/run-errors';
import { useReloadOnFocus } from '@/shared/hooks/use-reload-on-focus';

import type { CardRunRef } from '../model/board';

/** Onde está a leitura do processo do card: lendo, pronta ou com falha, com o motivo para a tela. */
export type CardRunPhase =
  | { readonly kind: 'loading' }
  | { readonly kind: 'ready' }
  | { readonly kind: 'failed'; readonly message: string };

/** O processo do card como o `run` o devolve: a execução mostrada e a linha do tempo dela, página a página. */
export interface CardRunReading {
  readonly phase: CardRunPhase;
  /** A execução da reserva do card ou, sem reserva, a última do card; `null` sem nenhuma ou com o início pendente. */
  readonly run: RunData | null;
  /** Do fato mais recente ao mais antigo. */
  readonly timeline: readonly TimelineEntry[];
  readonly hasMoreTimeline: boolean;
  readonly loadMoreTimeline: () => void;
  /** Lê de novo, sem tirar da tela o que ela mostra até a resposta chegar. */
  readonly reload: () => void;
  /** Lê de novo depois de uma falha. */
  readonly retry: () => void;
}

export interface UseCardRunParams {
  readonly workspaceId: string;
  readonly cardId: string;
  readonly reserved?: CardRunRef;
}

interface Snapshot {
  readonly phase: CardRunPhase;
  readonly run: RunData | null;
  readonly timeline: readonly TimelineEntry[];
  readonly timelineCursor: string | null;
}

const INITIAL: Snapshot = {
  phase: { kind: 'loading' },
  run: null,
  timeline: [],
  timelineCursor: null,
};

/**
 * WHY: as execuções do card vêm da mais antiga para a mais nova, 20 por página; um card com mais de 100 execuções
 * mostra a última das 100 primeiras, e a lista completa fica na tela de execuções.
 */
const MAX_CARD_RUN_PAGES = 5;

interface ReadParams {
  readonly api: RunApi;
  readonly workspaceId: string;
  readonly cardId: string;
  readonly reserved?: CardRunRef;
}

async function latestCardRun(
  params: ReadParams,
): Promise<ApiResult<RunData | null>> {
  const { api, workspaceId, cardId } = params;
  let latest: RunData | null = null;
  let cursor: string | undefined;
  for (let page = 0; page < MAX_CARD_RUN_PAGES; page += 1) {
    const result = await api.listCardRuns({ workspaceId, cardId, cursor });
    if (!result.ok) {
      return result;
    }
    latest = result.value.items.at(-1) ?? latest;
    if (result.value.nextCursor === null) {
      break;
    }
    cursor = result.value.nextCursor;
  }
  return succeeded(latest);
}

/** A execução da reserva; o `404` é o início que ainda não chegou ao `run`. */
async function shownRun(
  params: ReadParams,
): Promise<ApiResult<RunData | null>> {
  const { api, workspaceId, reserved } = params;
  if (reserved === undefined) {
    return latestCardRun(params);
  }
  const result = await api.viewRun({ workspaceId, runId: reserved.runId });
  if (!result.ok && isRunMissing(result.error)) {
    return succeeded(null);
  }
  return result;
}

async function readSnapshot(params: ReadParams): Promise<ApiResult<Snapshot>> {
  const read = await shownRun(params);
  if (!read.ok) {
    return read;
  }
  const run = read.value;
  if (run === null) {
    return succeeded({ ...INITIAL, phase: { kind: 'ready' } });
  }
  const timeline = await params.api.listTimeline({
    workspaceId: params.workspaceId,
    runId: run.runId,
  });
  if (!timeline.ok) {
    return timeline;
  }
  return succeeded({
    phase: { kind: 'ready' },
    run,
    timeline: timeline.value.items,
    timelineCursor: timeline.value.nextCursor,
  });
}

/**
 * O processo do card lido do serviço `run`: a execução da reserva (ou a última do card) e a primeira página da linha
 * do tempo, relidas quando a reserva muda, ao voltar para a aba e quando a seção pede. A resposta de um pedido que
 * ficou para trás é descartada.
 *
 * NOTE: a releitura silenciosa que falha deixa na tela o que já estava; só a primeira leitura mostra a falha.
 */
export function useCardRun(params: UseCardRunParams): CardRunReading {
  const { workspaceId, cardId, reserved } = params;
  const { runs: api } = usePanelApi();
  const [snapshot, setSnapshot] = useState<Snapshot>(INITIAL);
  const latestRequest = useRef(0);
  const runId = reserved?.runId;
  const startPending = reserved?.startPending ?? false;

  const read = useCallback(
    async (silent: boolean) => {
      latestRequest.current += 1;
      const request = latestRequest.current;
      if (!silent) {
        setSnapshot(INITIAL);
      }
      const reservation =
        runId === undefined ? undefined : { runId, startPending };
      const result = await readSnapshot({
        api,
        workspaceId,
        cardId,
        reserved: reservation,
      });
      if (request !== latestRequest.current) {
        return;
      }
      if (result.ok) {
        setSnapshot(result.value);
      } else if (!silent) {
        const message = runErrorMessage(result.error);
        setSnapshot({ ...INITIAL, phase: { kind: 'failed', message } });
      }
    },
    [api, workspaceId, cardId, runId, startPending],
  );

  useEffect(() => {
    void read(false);
  }, [read]);

  useReloadOnFocus({
    reload: () => void read(true),
    enabled: snapshot.phase.kind === 'ready',
  });

  function loadMoreTimeline() {
    const { run, timelineCursor } = snapshot;
    if (run === null || timelineCursor === null) {
      return;
    }
    const request = latestRequest.current;
    void api
      .listTimeline({ workspaceId, runId: run.runId, cursor: timelineCursor })
      .then((result) => {
        if (request !== latestRequest.current || !result.ok) {
          return;
        }
        setSnapshot((previous) => ({
          ...previous,
          timeline: [...previous.timeline, ...result.value.items],
          timelineCursor: result.value.nextCursor,
        }));
      });
  }

  return {
    phase: snapshot.phase,
    run: snapshot.run,
    timeline: snapshot.timeline,
    hasMoreTimeline: snapshot.timelineCursor !== null,
    loadMoreTimeline,
    reload: () => void read(true),
    retry: () => void read(false),
  };
}
