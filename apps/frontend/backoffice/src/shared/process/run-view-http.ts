import type { ApiError, ApiResult } from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type { BoardDetails, CardData } from '@/shared/api/board-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import type { CardApi } from '@/shared/api/card-api';
import type { ProcessApi } from '@/shared/api/process-api';
import type { ProcessDocumentPayload } from '@/shared/api/process-contract';
import { processErrorMessage } from '@/shared/api/process-errors';

import { type BoardCardRun, boardHref, readBoardCard } from './board-run';
import { serviceBoardContent } from './board-service-content';
import type { ProcessVersion } from './catalog';
import type { ProcessPlan } from './plan';
import {
  type RunView,
  type RunViewRefParams,
  runViewRef,
} from './run-view-store';

/** O que a API diz da execução de um card: a situação com o desenho da versão, ou o que falta para mostrá-la. */
export type RemoteRunView =
  | {
      readonly kind: 'ready';
      readonly view: RunView;
      /** Versão do processo em que a execução começou, com o desenho e o roteiro dela. */
      readonly version: ProcessVersion;
    }
  /** A leitura falhou (rede, servidor); dá para tentar de novo. */
  | { readonly kind: 'failed'; readonly message: string }
  | { readonly kind: 'no-board' }
  | { readonly kind: 'no-card'; readonly boardHref: string }
  | {
      readonly kind: 'no-run';
      readonly cardLabel: string;
      readonly backHref: string;
    }
  /** O servidor não tem o processo ou a versão em que a execução começou. */
  | { readonly kind: 'no-version'; readonly view: RunView };

/** O que a situação de uma execução lê da API: o quadro e o card no serviço `board`, e a versão do serviço `process`. */
export interface RunViewApi {
  readonly board: Pick<BoardApi, 'viewBoard'>;
  readonly cards: Pick<CardApi, 'viewCard'>;
  readonly processes: Pick<ProcessApi, 'readVersion'>;
}

/** Compila o desenho de uma versão no roteiro que o motor do navegador segue; `null` quando o desenho não é legível. */
export type PlanOfDocument = (
  document: ProcessDocumentPayload,
) => ProcessPlan | null;

export interface LoadRunViewParams {
  readonly api: RunViewApi;
  /** Workspace ativo, onde o quadro e o card moram. */
  readonly workspaceId: string;
  readonly ref: RunViewRefParams;
  /** Instante da leitura (ISO 8601); é a hora da situação mostrada. */
  readonly at: string;
  /** Como o desenho da versão vira roteiro: o serviço guarda só o grafo, e o motor do navegador segue o roteiro. */
  readonly planOf: PlanOfDocument;
}

function failedView(error: ApiError): RemoteRunView {
  return { kind: 'failed', message: boardErrorMessage(error) };
}

interface CardOnBoardParams {
  readonly ref: RunViewRefParams;
  readonly board: BoardDetails;
  readonly card: ApiResult<CardData>;
}

/**
 * O card pedido, lido no quadro dele, com o que o diagrama usa; `null` quando o serviço não tem o card, ou o tem noutro
 * quadro. O card arquivado também vale, porque o quadro ainda o abre para leitura.
 */
function cardOnBoard(params: CardOnBoardParams): BoardCardRun | null {
  const { ref, board, card } = params;
  if (!card.ok || card.value.boardId !== ref.boardId) {
    return null;
  }
  const content = serviceBoardContent({
    summary: board,
    columns: [{ columnId: card.value.columnId, cards: [card.value] }],
  });
  return readBoardCard({
    boardId: ref.boardId,
    board: content,
    cardId: ref.cardId,
  });
}

/**
 * Monta a situação de uma execução com o que a API guarda: o quadro dá o prefixo do código do card, o card dá a
 * execução dele, e a versão publicada do processo dá o desenho em que a execução começou.
 */
export async function loadRemoteRunView(
  params: LoadRunViewParams,
): Promise<RemoteRunView> {
  const { api, workspaceId, ref, at, planOf } = params;
  const [board, card] = await Promise.all([
    api.board.viewBoard({ workspaceId, boardId: ref.boardId }),
    api.cards.viewCard({ workspaceId, cardId: ref.cardId }),
  ]);
  if (!board.ok) {
    return board.error.kind === 'not-found'
      ? { kind: 'no-board' }
      : failedView(board.error);
  }
  if (!card.ok && card.error.kind !== 'not-found') {
    return failedView(card.error);
  }
  const found = cardOnBoard({ ref, board: board.value, card });
  if (found === null) {
    return { kind: 'no-card', boardHref: boardHref(ref.boardId) };
  }
  const { run, cardLabel, backHref } = found;
  if (run === undefined) {
    return { kind: 'no-run', cardLabel, backHref };
  }
  const view: RunView = {
    ref: runViewRef(ref),
    definitionId: run.definitionId,
    version: run.version,
    processName: run.name,
    cardLabel,
    backHref,
    run,
    savedAt: at,
  };
  const read = await api.processes.readVersion({
    workspaceId,
    processId: run.definitionId,
    version: run.version,
  });
  if (!read.ok) {
    return read.error.kind === 'not-found'
      ? { kind: 'no-version', view }
      : { kind: 'failed', message: processErrorMessage(read.error) };
  }
  const plan = planOf(read.value.document);
  if (plan === null) {
    return { kind: 'no-version', view };
  }
  const version: ProcessVersion = {
    version: read.value.version.number,
    publishedAt: read.value.version.at,
    documentText: JSON.stringify(read.value.document),
    plan,
  };
  return { kind: 'ready', view, version };
}
