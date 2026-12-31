import { succeeded } from '@/shared/api/api-result';
import type { CardExtrasApi } from '@/shared/api/card-extras-api';
import type { CommentData } from '@/shared/api/card-extras-contract';
import {
  CURRENT_PERSON_ID,
  type FakeComment,
  NOT_FOUND,
  pageOf,
  refusal,
  STALE_REVISION,
} from './fake-board-records';
import type { FakeWorld } from './fake-board-world';
import { createFakeAttachments } from './fake-card-attachments';

type CommentsApi = Pick<
  CardExtrasApi,
  'listComments' | 'addComment' | 'removeComment'
>;

/** WHY: o comentário não se edita, só se exclui; a revisão dele é sempre a primeira. */
const COMMENT_REVISION = 1;

interface CommentOfParams {
  readonly cardId: string;
  readonly comment: FakeComment;
}

function commentOf({ cardId, comment }: CommentOfParams): CommentData {
  return { ...comment, cardId, revision: COMMENT_REVISION };
}

interface DropCommentParams {
  readonly world: FakeWorld;
  readonly cardId: string;
  readonly commentId: string;
}

/** Tira o comentário do card, sem mudar a revisão dele. */
function dropComment({ world, cardId, commentId }: DropCommentParams): void {
  world.changeCard({
    cardId,
    change: (card) => ({
      ...card,
      comments: card.comments.filter((one) => one.id !== commentId),
    }),
  });
}

function removeCommentRoute(world: FakeWorld): CardExtrasApi['removeComment'] {
  return (removal) =>
    world.handle({
      call: { method: 'removeComment', ...removal },
      run: () =>
        world.onCard({
          cardId: removal.cardId,
          run: ({ card }) => {
            const comment = card.comments.find(
              (one) => one.id === removal.commentId,
            );
            if (!comment) {
              return refusal(NOT_FOUND);
            }
            if (comment.authorId !== CURRENT_PERSON_ID) {
              return refusal({ status: 403, code: 'forbidden' });
            }
            if (removal.revision !== COMMENT_REVISION) {
              return refusal(STALE_REVISION);
            }
            dropComment({ world, cardId: card.id, commentId: comment.id });
            return succeeded(undefined);
          },
        }),
    });
}

function createFakeComments(world: FakeWorld): CommentsApi {
  return {
    listComments: (listing) =>
      world.handle({
        call: { method: 'listComments' },
        run: () =>
          world.onCard({
            cardId: listing.cardId,
            run: ({ card }) => {
              const page = pageOf({
                items: card.comments,
                cursor: listing.cursor,
                size: world.pageSize(),
              });
              const items = page.items.map((comment) =>
                commentOf({ cardId: card.id, comment }),
              );
              return succeeded({ items, nextCursor: page.nextCursor });
            },
          }),
      }),
    addComment: (addition) =>
      world.handle({
        call: { method: 'addComment', ...addition },
        run: () =>
          world.onCard({
            cardId: addition.cardId,
            run: ({ card }) => {
              const comment: FakeComment = {
                id: world.nextId('m'),
                authorId: CURRENT_PERSON_ID,
                text: addition.text,
                createdAt: world.now(),
              };
              world.changeCard({
                cardId: card.id,
                change: (current) => ({
                  ...current,
                  comments: [...current.comments, comment],
                }),
              });
              return succeeded(commentOf({ cardId: card.id, comment }));
            },
          }),
      }),
    removeComment: removeCommentRoute(world),
  };
}

/** Os comentários, os anexos e o histórico semeado do card. */
export function createFakeCardExtras(world: FakeWorld): CardExtrasApi {
  return {
    ...createFakeComments(world),
    ...createFakeAttachments(world),
    listActivity: (listing) =>
      world.handle({
        call: { method: 'listActivity' },
        run: () =>
          world.onCard({
            cardId: listing.cardId,
            run: ({ card }) =>
              succeeded(
                pageOf({
                  items: world.activity(card.id),
                  cursor: listing.cursor,
                  size: world.pageSize(),
                }),
              ),
          }),
      }),
  };
}
