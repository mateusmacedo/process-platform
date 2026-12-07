import { cardAnswer, cardOf, placeNewCard } from './card-handlers';
import {
  type BoardAnswer,
  type BoardHandler,
  type BoardRequest,
  bodyOf,
  type HandlerTable,
  newId,
  refuseInput,
  requiredText,
  workspaceOf,
} from './handler';
import type { CardRecord, ChecklistItemRecord } from './records';
import { cardView, relationView } from './views';

const OK = 200;
const CREATED = 201;

function readCard(request: BoardRequest): CardRecord {
  return request.world.card(workspaceOf(request), request.params.cardId);
}

function checklistActivity(request: BoardRequest, card: CardRecord): void {
  const done = card.checklist.filter((item) => item.done).length;
  request.world.recordActivity({
    card,
    type: 'card.checklist-changed.v1',
    body: { total: card.checklist.length, done },
  });
}

function addItem(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  card.checklist.push({
    id: newId('item'),
    text: requiredText(bodyOf(request), 'text'),
    done: false,
  });
  checklistActivity(request, card);
  return cardAnswer(request, card);
}

function itemOf(request: BoardRequest, card: CardRecord): ChecklistItemRecord {
  const item = card.checklist.find(
    (candidate) => candidate.id === request.params.itemId,
  );
  if (item === undefined) {
    refuseInput(`Item desconhecido: ${request.params.itemId}.`);
  }
  return item;
}

function removeItem(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const item = itemOf(request, card);
  card.checklist = card.checklist.filter((candidate) => candidate !== item);
  checklistActivity(request, card);
  return cardAnswer(request, card);
}

function markItem(done: boolean): BoardHandler {
  return (request) => {
    const card = cardOf(request);
    itemOf(request, card).done = done;
    checklistActivity(request, card);
    return cardAnswer(request, card);
  };
}

function convertItem(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const card = cardOf(request);
  const item = itemOf(request, card);
  card.checklist = card.checklist.filter((candidate) => candidate !== item);
  card.revision += 1;
  const child = placeNewCard({
    world,
    board: world.boardOf(card),
    columnId: card.columnId,
    title: item.text,
    parent: card,
  });
  world.recordActivity({
    card,
    type: 'card.checklist-item-converted.v1',
    body: { text: item.text },
  });
  return {
    status: CREATED,
    body: cardView(world, child),
    revision: child.revision,
  };
}

function otherCard(request: BoardRequest, id: string): CardRecord {
  return request.world.card(workspaceOf(request), id);
}

function addBlocker(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const blocker = otherCard(request, request.params.blockerId);
  if (!card.blockedBy.includes(blocker.id)) {
    card.blockedBy.push(blocker.id);
  }
  request.world.recordActivity({
    card,
    type: 'card.blocker-added.v1',
    body: { blocker: { title: blocker.title } },
  });
  return cardAnswer(request, card);
}

function removeBlocker(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const blocker = otherCard(request, request.params.blockerId);
  card.blockedBy = card.blockedBy.filter((id) => id !== blocker.id);
  request.world.recordActivity({
    card,
    type: 'card.blocker-removed.v1',
    body: { blocker: { title: blocker.title } },
  });
  return cardAnswer(request, card);
}

function listRelations(request: BoardRequest): BoardAnswer {
  const card = readCard(request);
  const items = [];
  for (const id of card.relatedCardIds) {
    const related = request.world.cards.find(
      (candidate) => candidate.id === id,
    );
    if (related !== undefined) {
      items.push(relationView(request.world, related));
    }
  }
  return { status: OK, body: { items } };
}

/** As duas pontas da relação mudam juntas, como na transação do `board`. */
function relate(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const related = otherCard(request, request.params.relatedCardId);
  if (!card.relatedCardIds.includes(related.id)) {
    card.relatedCardIds.push(related.id);
    related.relatedCardIds.push(card.id);
    related.revision += 1;
  }
  request.world.recordActivity({
    card,
    type: 'card.relation-added.v1',
    body: { related: relationView(request.world, related) },
  });
  return cardAnswer(request, card);
}

function unrelate(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const related = otherCard(request, request.params.relatedCardId);
  card.relatedCardIds = card.relatedCardIds.filter((id) => id !== related.id);
  related.relatedCardIds = related.relatedCardIds.filter(
    (id) => id !== card.id,
  );
  related.revision += 1;
  request.world.recordActivity({
    card,
    type: 'card.relation-removed.v1',
    body: { related: relationView(request.world, related) },
  });
  return cardAnswer(request, card);
}

/** Os handlers do checklist, das dependências e das relações entre cards. */
export const CARD_LINK_HANDLERS: HandlerTable = {
  'post /cards/{cardId}/checklist': addItem,
  'delete /cards/{cardId}/checklist/{itemId}': removeItem,
  'post /cards/{cardId}/checklist/{itemId}/check': markItem(true),
  'post /cards/{cardId}/checklist/{itemId}/uncheck': markItem(false),
  'post /cards/{cardId}/checklist/{itemId}/convert': convertItem,
  'put /cards/{cardId}/blockers/{blockerId}': addBlocker,
  'delete /cards/{cardId}/blockers/{blockerId}': removeBlocker,
  'get /cards/{cardId}/relations': listRelations,
  'put /cards/{cardId}/relations/{relatedCardId}': relate,
  'delete /cards/{cardId}/relations/{relatedCardId}': unrelate,
};
