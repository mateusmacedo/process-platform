import { type BoardCard, type BoardLane, updateCardIn } from './board';
import type { CardComment } from './card-extras';
import { nextId } from './ids';

/** Tamanho máximo do texto de um comentário. */
export const MAX_COMMENT_LENGTH = 2000;

export interface AddCommentParams {
  readonly lanes: readonly BoardLane[];
  readonly cardId: string;
  readonly comment: Omit<CardComment, 'id'>;
}

/** Acrescenta o comentário no fim; texto vazio não muda nada, e o longo demais é cortado. */
export function addComment(params: AddCommentParams): readonly BoardLane[] {
  const text = params.comment.text.trim().slice(0, MAX_COMMENT_LENGTH);
  if (!text) {
    return params.lanes;
  }
  return updateCardIn({
    lanes: params.lanes,
    cardId: params.cardId,
    update: (card): BoardCard => {
      const comments = card.comments ?? [];
      const id = nextId({
        prefix: 'comment',
        taken: comments.map((item) => item.id),
      });
      return {
        ...card,
        comments: [...comments, { ...params.comment, id, text }],
      };
    },
  });
}

export interface RemoveCommentParams {
  readonly lanes: readonly BoardLane[];
  readonly cardId: string;
  readonly commentId: string;
}

export function removeComment(
  params: RemoveCommentParams,
): readonly BoardLane[] {
  return updateCardIn({
    lanes: params.lanes,
    cardId: params.cardId,
    update: (card) => {
      const comments = (card.comments ?? []).filter(
        (item) => item.id !== params.commentId,
      );
      if (comments.length === (card.comments ?? []).length) {
        return card;
      }
      return {
        ...card,
        comments: comments.length > 0 ? comments : undefined,
      };
    },
  });
}
