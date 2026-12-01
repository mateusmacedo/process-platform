import { type Board, type CardRelation, findCard } from './board';
import { applyChange } from './board-change';
import { cardKey } from './card-key';
import { startHistory } from './history';
import { addRelation, removeRelation } from './relations';

export type MirrorMode = 'add' | 'remove';

export interface MirrorRelationParams {
  /** Quadro de destino, como acabou de ser lido. */
  readonly board: Board;
  /** Card do quadro de destino que recebe ou perde a relação. */
  readonly cardId: string;
  /** A relação vista do card de destino: aponta o card de onde ela foi feita. */
  readonly relation: CardRelation;
  readonly mode: MirrorMode;
  /** Instante da mudança, ISO 8601. */
  readonly at: string;
}

/** `missing`: o card de destino não está nas colunas do quadro. */
export type MirrorOutcome =
  | { readonly kind: 'changed'; readonly board: Board }
  | { readonly kind: 'unchanged' }
  | { readonly kind: 'missing' };

/**
 * A ponta da relação no outro quadro: o card de destino ganha ou perde a relação, com o registro no histórico dele.
 * Repetir o pedido não muda nada, então a gravação pode ser tentada de novo depois de um conflito.
 */
export function mirrorRelation(params: MirrorRelationParams): MirrorOutcome {
  const { board, cardId, relation, mode, at } = params;
  if (findCard({ lanes: board.lanes, cardId }) === undefined) {
    return { kind: 'missing' };
  }
  const lanes =
    mode === 'add'
      ? addRelation({ lanes: board.lanes, cardId, relation })
      : removeRelation({ lanes: board.lanes, cardId, target: relation });
  if (lanes === board.lanes) {
    return { kind: 'unchanged' };
  }
  const history = applyChange({
    history: startHistory(board),
    next: { ...board, lanes },
    log: true,
    at,
  });
  return { kind: 'changed', board: history.present };
}

/** Card que pode ser escolhido para a relação: o código e a coluna ajudam a achá-lo na lista. */
export interface RelatedCard {
  readonly id: string;
  readonly key: string;
  readonly title: string;
  readonly laneTitle: string;
}

/** Os cards das colunas do quadro, na ordem da tela, como opções de relação. */
export function relatedCardsOf(board: Board): readonly RelatedCard[] {
  const cards: RelatedCard[] = [];
  for (const lane of board.lanes) {
    for (const card of lane.cards) {
      const key = cardKey({ card, prefix: board.config.keyPrefix });
      cards.push({
        id: card.id,
        key,
        title: card.title,
        laneTitle: lane.title,
      });
    }
  }
  return cards;
}
