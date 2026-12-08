import { admit, admitMove, placeNewCard, positionIn } from './card-placement';
import {
  type BoardAnswer,
  type BoardRequest,
  boardOfPath,
  bodyOf,
  cardInWorkspace,
  cardOfPath,
  expectRevision,
  type HandlerTable,
} from './handler';
import type { CardRecord, JsonObject } from './records';
import { cardView } from './views';

const OK = 200;
const CREATED = 201;

/** O card do pedido, já conferida a revisão de `If-Match`. */
export function cardOf(request: BoardRequest): CardRecord {
  const card = cardOfPath(request);
  expectRevision({ request, current: card.revision });
  return card;
}

export interface CardChange {
  readonly request: BoardRequest;
  /** O card já com a mudança do comando, ainda na revisão lida. */
  readonly card: CardRecord;
}

/** Grava o card na revisão seguinte e responde com ele, depois de um comando que o mudou. */
export function commitCard({ request, card }: CardChange): BoardAnswer {
  const saved = request.world.saveCard({
    ...card,
    revision: card.revision + 1,
  });
  return {
    status: OK,
    body: cardView({ world: request.world, card: saved }),
    revision: saved.revision,
  };
}

function createCard(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const board = boardOfPath(request);
  const body = bodyOf(request);
  const column = world.column({
    board,
    columnId: body.requiredText('columnId'),
  });
  admit({ world, board, column });
  const parentId = body.text('parentId');
  const parent =
    parentId === undefined
      ? undefined
      : cardInWorkspace({ request, cardId: parentId });
  const card = placeNewCard({
    world,
    board,
    columnId: column.id,
    title: body.requiredText('title'),
    description: body.text('description'),
    parent,
  });
  return {
    status: CREATED,
    body: cardView({ world, card }),
    revision: card.revision,
  };
}

function viewCard(request: BoardRequest): BoardAnswer {
  const card = cardOfPath(request);
  return {
    status: OK,
    body: cardView({ world: request.world, card }),
    revision: card.revision,
  };
}

interface FieldMerge {
  readonly fields: JsonObject;
  /** Os campos que mudam; `null` tira o campo do card. */
  readonly changes: JsonObject;
}

function mergedFields({ fields, changes }: FieldMerge): JsonObject {
  const merged: Record<string, unknown> = { ...fields };
  for (const [name, value] of Object.entries(changes)) {
    if (value === null) {
      delete merged[name];
    } else {
      merged[name] = value;
    }
  }
  return merged;
}

function editCard(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const body = bodyOf(request);
  const title = body.text('title');
  if (title !== undefined && title !== card.title) {
    request.world.recordActivity({
      card,
      type: 'card.retitled.v1',
      body: { title },
    });
  }
  const changes = body.object('fields');
  const fields =
    changes === undefined
      ? card.fields
      : mergedFields({ fields: card.fields, changes });
  const edited: CardRecord = {
    ...card,
    title: title ?? card.title,
    description: body.text('description') ?? card.description,
    fields,
  };
  return commitCard({ request, card: edited });
}

function moveCard(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const card = cardOf(request);
  const board = world.boardOf(card);
  const body = bodyOf(request);
  const column = world.column({
    board,
    columnId: body.requiredText('columnId'),
  });
  admitMove({ world, board, column, card });
  const position = positionIn({
    world,
    board,
    columnId: column.id,
    beforeCardId: body.text('beforeCardId'),
    card,
  });
  world.recordActivity({
    card,
    type: 'card.moved.v1',
    body: { fromColumnId: card.columnId, toColumnId: column.id },
  });
  return commitCard({
    request,
    card: { ...card, position, columnId: column.id },
  });
}

/** Os handlers do card: criação, leitura, edição e movimento. */
export const CARD_HANDLERS: HandlerTable = {
  'post /boards/{boardId}/cards': createCard,
  'get /cards/{cardId}': viewCard,
  'patch /cards/{cardId}': editCard,
  'post /cards/{cardId}/moves': moveCard,
};
