import { cardOf, commitCard } from './card-handlers';
import { placeNewCard } from './card-placement';
import {
  type BoardAnswer,
  type BoardHandler,
  type BoardRequest,
  bodyOf,
  cardInWorkspace,
  cardOfPath,
  type HandlerTable,
  newId,
  refuseInput,
} from './handler';
import type { CardRecord, ChecklistItemRecord } from './records';
import { replaceById } from './replace-by-id';
import { cardView, relationView } from './views';

const OK = 200;
const CREATED = 201;

interface ChecklistChange {
  readonly request: BoardRequest;
  /** O card com o checklist já mudado. */
  readonly card: CardRecord;
}

/** Grava o checklist mudado, com o evento de quantos itens há e quantos estão feitos. */
function commitChecklist({ request, card }: ChecklistChange): BoardAnswer {
  const done = card.checklist.filter((item) => item.done).length;
  request.world.recordActivity({
    card,
    type: 'card.checklist-changed.v1',
    body: { total: card.checklist.length, done },
  });
  return commitCard({ request, card });
}

function addItem(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const item: ChecklistItemRecord = {
    id: newId('item'),
    text: bodyOf(request).requiredText('text'),
    done: false,
  };
  const checklist = [...card.checklist, item];
  return commitChecklist({ request, card: { ...card, checklist } });
}

interface ItemPick {
  readonly request: BoardRequest;
  readonly card: CardRecord;
}

/** O item do caminho (`{itemId}`), que precisa estar no checklist do card. */
function itemOf({ request, card }: ItemPick): ChecklistItemRecord {
  const item = card.checklist.find(
    (candidate) => candidate.id === request.params.itemId,
  );
  if (item === undefined) {
    refuseInput(`Item desconhecido: ${request.params.itemId}.`);
  }
  return item;
}

function withoutItem({ request, card }: ItemPick): CardRecord {
  const item = itemOf({ request, card });
  const checklist = card.checklist.filter(
    (candidate) => candidate.id !== item.id,
  );
  return { ...card, checklist };
}

function removeItem(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  return commitChecklist({ request, card: withoutItem({ request, card }) });
}

function markItem(done: boolean): BoardHandler {
  return (request) => {
    const card = cardOf(request);
    const marked = { ...itemOf({ request, card }), done };
    const checklist = replaceById({ list: card.checklist, next: marked });
    return commitChecklist({ request, card: { ...card, checklist } });
  };
}

/** Tira o item do checklist e cria com o texto dele um card filho; a resposta é o filho. */
function convertItem(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const card = cardOf(request);
  const item = itemOf({ request, card });
  const parent = world.saveCard({
    ...withoutItem({ request, card }),
    revision: card.revision + 1,
  });
  const child = placeNewCard({
    world,
    board: world.boardOf(parent),
    columnId: parent.columnId,
    title: item.text,
    parent,
  });
  world.recordActivity({
    card: parent,
    type: 'card.checklist-item-converted.v1',
    body: { text: item.text },
  });
  return {
    status: CREATED,
    body: cardView({ world, card: child }),
    revision: child.revision,
  };
}

interface OtherCard {
  readonly request: BoardRequest;
  /** O parâmetro do caminho com o id do outro card. */
  readonly param: 'blockerId' | 'relatedCardId';
}

function otherCard({ request, param }: OtherCard): CardRecord {
  return cardInWorkspace({ request, cardId: request.params[param] });
}

function addBlocker(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const blocker = otherCard({ request, param: 'blockerId' });
  const blockedBy = card.blockedBy.includes(blocker.id)
    ? card.blockedBy
    : [...card.blockedBy, blocker.id];
  request.world.recordActivity({
    card,
    type: 'card.blocker-added.v1',
    body: { blocker: { title: blocker.title } },
  });
  return commitCard({ request, card: { ...card, blockedBy } });
}

function removeBlocker(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const blocker = otherCard({ request, param: 'blockerId' });
  const blockedBy = card.blockedBy.filter((id) => id !== blocker.id);
  request.world.recordActivity({
    card,
    type: 'card.blocker-removed.v1',
    body: { blocker: { title: blocker.title } },
  });
  return commitCard({ request, card: { ...card, blockedBy } });
}

function listRelations(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const card = cardOfPath(request);
  const items = [];
  for (const id of card.relatedCardIds) {
    const related = world.cards.find((candidate) => candidate.id === id);
    if (related !== undefined) {
      items.push(relationView({ world, card: related }));
    }
  }
  return { status: OK, body: { items } };
}

/** As duas pontas da relação mudam juntas, como na transação do `board`. */
function relate(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const card = cardOf(request);
  let related = otherCard({ request, param: 'relatedCardId' });
  let relatedCardIds = card.relatedCardIds;
  if (!card.relatedCardIds.includes(related.id)) {
    relatedCardIds = [...card.relatedCardIds, related.id];
    related = world.saveCard({
      ...related,
      relatedCardIds: [...related.relatedCardIds, card.id],
      revision: related.revision + 1,
    });
  }
  world.recordActivity({
    card,
    type: 'card.relation-added.v1',
    body: { related: relationView({ world, card: related }) },
  });
  return commitCard({ request, card: { ...card, relatedCardIds } });
}

function unrelate(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const card = cardOf(request);
  const found = otherCard({ request, param: 'relatedCardId' });
  const related = world.saveCard({
    ...found,
    relatedCardIds: found.relatedCardIds.filter((id) => id !== card.id),
    revision: found.revision + 1,
  });
  world.recordActivity({
    card,
    type: 'card.relation-removed.v1',
    body: { related: relationView({ world, card: related }) },
  });
  const relatedCardIds = card.relatedCardIds.filter((id) => id !== related.id);
  return commitCard({ request, card: { ...card, relatedCardIds } });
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
