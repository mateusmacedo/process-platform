import { succeeded } from '@/shared/api/api-result';
import type { CardExtrasApi } from '@/shared/api/card-extras-api';
import type { CommentData } from '@/shared/api/card-extras-contract';
import type { CardLegacyApi } from '@/shared/api/legacy-api';
import { isRecord } from '@/shared/process/stored-values';
import {
  CURRENT_PERSON_ID,
  type FakeComment,
  NOT_FOUND,
  pageOf,
  refusal,
} from './fake-board-records';
import type { FakeWorld } from './fake-board-world';
import { createFakeAttachments } from './fake-card-attachments';
import { changedCard } from './fake-card-core';

type CommentsApi = Pick<
  CardExtrasApi,
  'listComments' | 'addComment' | 'removeComment'
>;

interface CommentOfParams {
  readonly cardId: string;
  readonly comment: FakeComment;
}

function commentOf({ cardId, comment }: CommentOfParams): CommentData {
  return { ...comment, cardId };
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

/** Os comentários, os anexos, o histórico semeado e os campos de transição do card. */
export function createFakeCardExtras(
  world: FakeWorld,
): CardExtrasApi & CardLegacyApi {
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
    storeCardLegacy: (choice) =>
      world.handle({
        call: { method: 'storeCardLegacy', ...choice },
        run: () => {
          const value = isRecord(choice.value) ? choice.value : null;
          return changedCard({
            world,
            cardId: choice.cardId,
            change: (card) =>
              choice.field === 'process'
                ? { ...card, legacyProcess: value }
                : { ...card, legacyStepOf: value },
          });
        },
      }),
  };
}
