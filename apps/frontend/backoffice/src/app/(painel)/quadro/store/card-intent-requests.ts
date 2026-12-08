import { type Board, findCard } from '../model/board';
import type { CardDetailIntent, CardTreeIntent } from './board-intents';
import {
  acceptCard,
  type IntentRequest,
  type Outcome,
  parentOnScreen,
} from './intent-acceptance';
import type { ServiceCardParams } from './service-cards';
import { cardTreeIds, withCard, withoutCards } from './service-cards';

/** As intenções sobre o conteúdo do card e a posição dele entre os outros. */
export type CardChangeIntent = CardDetailIntent | CardTreeIntent;

interface CardOnBoardParams {
  readonly board: Board;
  readonly cardId: string;
}

function hasChildrenOnBoard({ board, cardId }: CardOnBoardParams): boolean {
  const card = findCard({ lanes: board.lanes, cardId })?.card;
  return (card?.children?.total ?? 0) > 0;
}

function sendDetailIntent(params: IntentRequest<CardDetailIntent>): Outcome {
  const { scope, intent, idempotencyKey } = params;
  const cards = scope.api.cards;
  const onCard = {
    workspaceId: scope.workspaceId,
    cardId: intent.cardId,
    idempotencyKey,
  };
  switch (intent.kind) {
    case 'set-card-type':
      return acceptCard({
        scope,
        sent: cards.chooseCardType({
          ...onCard,
          typeId: intent.typeId,
          fields: intent.fields,
        }),
      });
    case 'card-label':
      return acceptCard({
        scope,
        sent: cards.chooseCardLabel({
          ...onCard,
          labelId: intent.labelId,
          on: intent.on,
        }),
      });
    case 'due':
      return acceptCard({
        scope,
        sent: cards.chooseDue({ ...onCard, date: intent.date }),
      });
    case 'due-done':
      return acceptCard({
        scope,
        sent: cards.completeDue({ ...onCard, done: intent.done }),
      });
    case 'assignee':
      return acceptCard({
        scope,
        sent: cards.chooseAssignee({ ...onCard, personId: intent.personId }),
      });
    case 'add-checklist-item':
      return acceptCard({
        scope,
        sent: cards.addChecklistItem({ ...onCard, text: intent.text }),
      });
    case 'check-item':
      return acceptCard({
        scope,
        sent: cards.checkChecklistItem({
          ...onCard,
          itemId: intent.itemId,
          done: intent.done,
        }),
      });
    case 'remove-checklist-item':
      return acceptCard({
        scope,
        sent: cards.removeChecklistItem({ ...onCard, itemId: intent.itemId }),
      });
    case 'convert-checklist-item':
      return acceptCard({
        scope,
        sent: cards.convertChecklistItem({ ...onCard, itemId: intent.itemId }),
        placement: { kind: 'end' },
        created: true,
        followUp: () => ({ cards: [intent.cardId] }),
      });
  }
}

interface ApplyCopyParams extends ServiceCardParams {
  readonly originalId: string;
}

/** A cópia logo abaixo do original; a cópia com descendentes relê o quadro, porque só a do card escolhido volta. */
function applyCopy({ board, card, originalId }: ApplyCopyParams): Board {
  if (hasChildrenOnBoard({ board, cardId: originalId })) {
    return board;
  }
  return withCard({
    board,
    card,
    placement: { kind: 'after', cardId: originalId },
  });
}

function sendTreeIntent(params: IntentRequest<CardTreeIntent>): Outcome {
  const { scope, intent, idempotencyKey } = params;
  const cards = scope.api.cards;
  const onCard = {
    workspaceId: scope.workspaceId,
    cardId: intent.cardId,
    idempotencyKey,
  };
  switch (intent.kind) {
    case 'parent':
      return acceptCard({
        scope,
        sent: cards.chooseParent({ ...onCard, parentId: intent.parentId }),
        followUp: ({ before, card }) => ({
          cards: [
            parentOnScreen({ board: before, cardId: intent.cardId }),
            card.parentId ?? undefined,
          ],
        }),
      });
    case 'blocker':
      return acceptCard({
        scope,
        sent: cards.chooseBlocker({
          ...onCard,
          blockerId: intent.blockerId,
          on: intent.on,
        }),
      });
    case 'archive-card':
      return acceptCard({
        scope,
        sent: cards.archiveCard(onCard),
        apply: ({ board }) =>
          withoutCards({
            board,
            ids: cardTreeIds({ board, cardId: intent.cardId }),
          }),
        followUp: ({ before }) => ({
          layout: true,
          cards: [parentOnScreen({ board: before, cardId: intent.cardId })],
        }),
      });
    case 'restore-card':
      return acceptCard({
        scope,
        sent: cards.restoreCard(onCard),
        apply: ({ board }) => board,
        followUp: () => ({ board: true }),
      });
    case 'copy-card':
      return acceptCard({
        scope,
        sent: cards.copyCard(onCard),
        created: true,
        apply: ({ board, card }) =>
          applyCopy({ board, card, originalId: intent.cardId }),
        followUp: ({ before }) =>
          hasChildrenOnBoard({ board: before, cardId: intent.cardId })
            ? { board: true }
            : {
                cards: [
                  parentOnScreen({ board: before, cardId: intent.cardId }),
                ],
              },
      });
    case 'relation':
      return acceptCard({
        scope,
        sent: cards.chooseRelation({
          ...onCard,
          relatedCardId: intent.relatedCardId,
          on: intent.on,
        }),
      });
  }
}

const DETAIL_KINDS: ReadonlySet<string> = new Set<CardDetailIntent['kind']>([
  'set-card-type',
  'card-label',
  'due',
  'due-done',
  'assignee',
  'add-checklist-item',
  'check-item',
  'remove-checklist-item',
  'convert-checklist-item',
]);

function isDetailIntent(intent: CardChangeIntent): intent is CardDetailIntent {
  return DETAIL_KINDS.has(intent.kind);
}

/** Envia a intenção sobre o conteúdo do card ou a posição dele. */
export function sendCardChangeIntent(
  params: IntentRequest<CardChangeIntent>,
): Outcome {
  const { scope, intent, idempotencyKey } = params;
  if (isDetailIntent(intent)) {
    return sendDetailIntent({ scope, intent, idempotencyKey });
  }
  return sendTreeIntent({ scope, intent, idempotencyKey });
}
