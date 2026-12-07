import type { CardData } from '@/shared/api/board-contract';
import { boardErrorMessage } from '@/shared/api/board-errors';
import type { PanelApi } from '@/shared/api/panel-api';

/** Um card de outro quadro que pode receber a relação, com a coluna em que está. */
export interface RelatedCard {
  readonly id: string;
  readonly key: string;
  readonly title: string;
  readonly laneTitle: string;
}

export type RelatedCardsRead =
  | { readonly ok: true; readonly cards: readonly RelatedCard[] }
  | { readonly ok: false; readonly message: string };

/** Os outros quadros, de onde saem os cards que podem ser relacionados; quem grava as duas pontas é o serviço. */
export interface RelatedBoards {
  readonly cards: (boardId: string) => Promise<RelatedCardsRead>;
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
  };
}
