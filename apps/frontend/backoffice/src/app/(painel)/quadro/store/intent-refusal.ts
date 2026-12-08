import type { ApiError } from '@/shared/api/api-result';
import {
  boardErrorCode,
  boardErrorMessage,
  wipLimitMessage,
} from '@/shared/api/board-errors';

import { type Board, type BoardLane, findCard } from '../model/board';
import type { BoardIntent, IntentOutcome } from './board-intents';
import type { BoardReads } from './board-reads';

export type Refusal = Extract<IntentOutcome, { readonly kind: 'refused' }>;

export interface RefusalParams {
  readonly intent: BoardIntent;
  readonly error: ApiError;
  /** O quadro confirmado antes da recusa. */
  readonly board: Board | null;
  readonly reads: Pick<
    BoardReads,
    'readLayout' | 'readKnownCard' | 'rereadColumns'
  >;
}

type MoveIntent = Extract<BoardIntent, { readonly kind: 'move-card' }>;

interface MovedColumnsParams {
  readonly intent: MoveIntent;
  readonly origin: BoardLane | undefined;
}

/** As colunas do movimento recusado: a de destino, que outra pessoa encheu, e a de origem, de onde o card dela pode ter saído. */
function movedColumns({ intent, origin }: MovedColumnsParams): string[] {
  const columns = [intent.columnId];
  if (origin && origin.id !== intent.columnId) {
    columns.push(origin.id);
  }
  return columns;
}

interface WipRefusalParams extends RefusalParams {
  readonly intent: MoveIntent;
}

async function wipRefusal(params: WipRefusalParams): Promise<string> {
  const { intent, error, board, reads } = params;
  const lanes = board?.lanes ?? [];
  const origin = findCard({ lanes, cardId: intent.cardId })?.lane;
  const known = lanes.find((lane) => lane.id === intent.columnId);
  const details = await reads.readLayout();
  await reads.rereadColumns(movedColumns({ intent, origin }));
  const column = details?.columns.find((item) => item.id === intent.columnId);
  const limit = column?.wip?.limit ?? known?.wipLimit;
  const columnName = column?.name ?? known?.title;
  if (!origin || limit === undefined || columnName === undefined) {
    return boardErrorMessage(error);
  }
  const occupancy = column?.cardCount ?? known?.cardCount ?? limit;
  return wipLimitMessage({
    columnName,
    occupancy,
    limit,
    currentColumnName: origin.title,
  });
}

/** O card de que a intenção trata, para reler no `412`; a intenção do quadro relê as colunas e os catálogos. */
function cardOf(intent: BoardIntent): string | undefined {
  return 'cardId' in intent ? intent.cardId : undefined;
}

/**
 * A recusa do serviço em uma frase para a tela. No limite da coluna, relê as colunas para dizer a ocupação e os cards
 * das duas colunas do movimento, para a tela mostrar o card que encheu a de destino; no `412`,
 * relê o card ou as colunas e os catálogos, para a próxima tentativa sair com a revisão nova; nos campos do tipo, leva
 * os campos recusados.
 */
export async function refusalOf(params: RefusalParams): Promise<Refusal> {
  const { intent, error, reads } = params;
  const code = boardErrorCode(error);
  if (code === 'column_wip_limit' && intent.kind === 'move-card') {
    return {
      kind: 'refused',
      message: await wipRefusal({ ...params, intent }),
    };
  }
  if (code === 'precondition_failed') {
    const cardId = cardOf(intent);
    if (cardId !== undefined) {
      await reads.readKnownCard(cardId);
    } else {
      await reads.readLayout();
    }
  }
  const fields = error.problem?.fields;
  return {
    kind: 'refused',
    message: boardErrorMessage(error),
    fields: fields && fields.length > 0 ? fields : undefined,
  };
}
