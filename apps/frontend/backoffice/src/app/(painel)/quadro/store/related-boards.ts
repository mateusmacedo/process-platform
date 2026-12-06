import type { CardData } from '@/shared/api/board-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import type { PanelApi } from '@/shared/api/panel-api';
import { boardStorageKey } from '@/shared/board/storage-keys';
import { readStorage, writeStorage } from '../browser-storage';
import type { Board, CardRelation } from '../model/board';
import {
  type MirrorMode,
  mirrorRelation,
  type RelatedCard,
  relatedCardsOf,
} from '../model/relation-mirror';
import { parseStoredBoard, serializeBoard } from '../model/storage';

export type RelatedCardsRead =
  | { readonly ok: true; readonly cards: readonly RelatedCard[] }
  | { readonly ok: false; readonly message: string };

export type MirrorResult =
  | { readonly ok: true }
  | { readonly ok: false; readonly message: string };

export interface MirrorRequest {
  readonly boardId: string;
  readonly cardId: string;
  /** A relação vista do card de destino: aponta o card de onde ela foi feita. */
  readonly relation: CardRelation;
  readonly mode: MirrorMode;
  readonly at: string;
}

/** Os outros quadros, de onde saem os cards que podem ser relacionados e onde fica a outra ponta de cada relação. */
export interface RelatedBoards {
  readonly cards: (boardId: string) => Promise<RelatedCardsRead>;
  /** Grava a outra ponta da relação; o card que já não existe só impede acrescentar, não tirar. */
  readonly mirror: (request: MirrorRequest) => Promise<MirrorResult>;
}

export const UNREADABLE_RELATED =
  'Não foi possível ler o outro quadro. Tente de novo.';
export const MISSING_RELATED =
  'O card escolhido não está mais no outro quadro.';
const NOT_SAVED = 'Não foi possível gravar a relação no navegador.';

interface ApplyMirrorParams {
  readonly board: Board;
  readonly request: MirrorRequest;
}

/** O quadro de destino com a relação aplicada, `null` quando nada muda, ou a recusa. */
type MirrorPlan =
  | { readonly kind: 'write'; readonly board: Board }
  | { readonly kind: 'skip' }
  | { readonly kind: 'refuse'; readonly message: string };

function planMirror({ board, request }: ApplyMirrorParams): MirrorPlan {
  const { cardId, relation, mode, at } = request;
  const outcome = mirrorRelation({ board, cardId, relation, mode, at });
  if (outcome.kind === 'changed') {
    return { kind: 'write', board: outcome.board };
  }
  if (outcome.kind === 'missing' && mode === 'add') {
    return { kind: 'refuse', message: MISSING_RELATED };
  }
  return { kind: 'skip' };
}

const MIRRORED: MirrorResult = { ok: true };

function refusal(message: string): MirrorResult {
  return { ok: false, message };
}

/** Os outros quadros gravados neste navegador, cada um na chave dele. */
export function createBrowserRelatedBoards(): RelatedBoards {
  return {
    async cards(boardId) {
      const board = parseStoredBoard(readStorage(boardStorageKey(boardId)));
      if (board === null) {
        return { ok: false, message: UNREADABLE_RELATED };
      }
      return { ok: true, cards: relatedCardsOf(board) };
    },
    async mirror(request) {
      const key = boardStorageKey(request.boardId);
      const board = parseStoredBoard(readStorage(key));
      if (board === null) {
        return request.mode === 'remove'
          ? MIRRORED
          : refusal(UNREADABLE_RELATED);
      }
      const plan = planMirror({ board, request });
      if (plan.kind === 'refuse') {
        return refusal(plan.message);
      }
      if (plan.kind === 'skip') {
        return MIRRORED;
      }
      const saved = writeStorage({ key, value: serializeBoard(plan.board) });
      return saved ? MIRRORED : refusal(NOT_SAVED);
    },
  };
}

export interface ServiceRelatedBoardsParams {
  readonly api: Pick<PanelApi, 'board' | 'cards'>;
  readonly workspaceId: string;
}

interface ColumnRead {
  readonly boardId: string;
  readonly columnId: string;
}

type CardsRead =
  | { readonly ok: true; readonly cards: readonly CardData[] }
  | { readonly ok: false; readonly message: string };

/**
 * Os outros quadros do workspace no serviço `board`: os cards de cada coluna, todas as páginas, como opções de relação.
 * A outra ponta não é gravada aqui, porque o serviço grava as duas na mesma transação.
 */
export function createServiceRelatedBoards(
  params: ServiceRelatedBoardsParams,
): RelatedBoards {
  const { api, workspaceId } = params;

  async function columnCards({
    boardId,
    columnId,
  }: ColumnRead): Promise<CardsRead> {
    const cards: CardData[] = [];
    let cursor: string | undefined;
    do {
      const page = await api.cards.listCards({
        workspaceId,
        boardId,
        columnId,
        cursor,
      });
      if (!page.ok) {
        return { ok: false, message: boardErrorMessage(page.error) };
      }
      cards.push(...page.value.items);
      cursor = page.value.nextCursor ?? undefined;
    } while (cursor !== undefined);
    return { ok: true, cards };
  }

  return {
    async cards(boardId) {
      const board = await api.board.viewBoard({ workspaceId, boardId });
      if (!board.ok) {
        return { ok: false, message: boardErrorMessage(board.error) };
      }
      const related: RelatedCard[] = [];
      for (const column of board.value.columns) {
        const read = await columnCards({ boardId, columnId: column.id });
        if (!read.ok) {
          return read;
        }
        for (const card of read.cards) {
          related.push({
            id: card.id,
            key: card.code,
            title: card.title,
            laneTitle: column.name,
          });
        }
      }
      return { ok: true, cards: related };
    },
    mirror: () => Promise.resolve(MIRRORED),
  };
}
