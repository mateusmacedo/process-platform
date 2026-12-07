import {
  type BoardAnswer,
  type BoardHandler,
  type BoardRequest,
  bodyOf,
  expectRevision,
  type HandlerTable,
  newId,
  refuseConflict,
  refuseInput,
  requiredText,
  textOf,
  workspaceOf,
} from './handler';
import type {
  BoardRecord,
  CardTypeRecord,
  ColumnRecord,
  JsonObject,
} from './records';
import { cardTypeView, cardView, columnView } from './views';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;

interface OnColumn {
  readonly board: BoardRecord;
  readonly column: ColumnRecord;
}

function boardOf(request: BoardRequest): BoardRecord {
  return request.world.board(workspaceOf(request), request.params.boardId);
}

function columnOf(request: BoardRequest): OnColumn {
  const board = boardOf(request);
  const column = request.world.column(board, request.params.columnId);
  expectRevision(request, column.revision);
  return { board, column };
}

function columnAnswer(request: BoardRequest, on: OnColumn): BoardAnswer {
  on.column.revision += 1;
  const body = columnView({ world: request.world, ...on });
  return { status: OK, body, revision: on.column.revision };
}

function listCards(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  const columnId = request.query.get('columnId') ?? '';
  const search = (request.query.get('query') ?? '').toLowerCase();
  const items = request.world
    .columnCards(board, columnId)
    .filter((card) => card.title.toLowerCase().includes(search))
    .map((card) => cardView(request.world, card));
  return { status: OK, body: { items, nextCursor: null } };
}

function addColumn(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  const column: ColumnRecord = {
    id: newId('column'),
    name: requiredText(bodyOf(request), 'name'),
    wip: null,
    hidden: false,
    locked: false,
    revision: 1,
  };
  board.columns.push(column);
  const body = columnView({ world: request.world, board, column });
  return { status: CREATED, body, revision: column.revision };
}

function renameColumn(request: BoardRequest): BoardAnswer {
  const on = columnOf(request);
  on.column.name = textOf(bodyOf(request), 'name') ?? on.column.name;
  return columnAnswer(request, on);
}

function removeColumn(request: BoardRequest): BoardAnswer {
  const { board, column } = columnOf(request);
  const hasCards = request.world.cards.some(
    (card) => card.boardId === board.id && card.columnId === column.id,
  );
  if (hasCards) {
    refuseConflict('column_has_cards', 'A coluna ainda tem cards.');
  }
  board.columns = board.columns.filter((candidate) => candidate !== column);
  if (board.doneColumnId === column.id) {
    board.doneColumnId = null;
  }
  return { status: NO_CONTENT };
}

function flag(name: 'hidden' | 'locked', value: boolean): BoardHandler {
  return (request) => {
    const on = columnOf(request);
    on.column[name] = value;
    return columnAnswer(request, on);
  };
}

function moveColumn(request: BoardRequest): BoardAnswer {
  const on = columnOf(request);
  const index = bodyOf(request).index;
  if (typeof index !== 'number' || index < 0) {
    refuseInput('O índice da coluna é obrigatório.');
  }
  const others = on.board.columns.filter((column) => column !== on.column);
  const target = Math.min(index, others.length);
  others.splice(target, 0, on.column);
  on.board.columns = others;
  return columnAnswer(request, on);
}

function setWipLimit(request: BoardRequest): BoardAnswer {
  const on = columnOf(request);
  const body = bodyOf(request);
  const limit = body.limit;
  if (typeof limit !== 'number' || limit < 1) {
    refuseInput('O limite precisa ser maior que zero.');
  }
  on.column.wip = { limit, strict: body.strict === true };
  return columnAnswer(request, on);
}

function clearWipLimit(request: BoardRequest): BoardAnswer {
  const on = columnOf(request);
  on.column.wip = null;
  return columnAnswer(request, on);
}

interface OnCardType {
  readonly board: BoardRecord;
  readonly cardType: CardTypeRecord;
}

function cardTypeOf(request: BoardRequest): OnCardType {
  const board = boardOf(request);
  const cardType = board.cardTypes.find(
    (candidate) => candidate.id === request.params.typeId,
  );
  if (cardType === undefined) {
    refuseInput(`Tipo desconhecido: ${request.params.typeId}.`);
  }
  expectRevision(request, cardType.revision);
  return { board, cardType };
}

function cardTypeAnswer(
  request: BoardRequest,
  cardType: CardTypeRecord,
): BoardAnswer {
  cardType.revision += 1;
  const body = cardTypeView({ world: request.world, cardType });
  return { status: OK, body, revision: cardType.revision };
}

function createCardType(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  const body = bodyOf(request);
  const fields = body.fields;
  const cardType: CardTypeRecord = {
    id: newId('type'),
    name: requiredText(body, 'name'),
    color: requiredText(body, 'color'),
    fields:
      typeof fields === 'object' && fields !== null
        ? (fields as JsonObject)
        : {},
    revision: 1,
  };
  board.cardTypes.push(cardType);
  const view = cardTypeView({ world: request.world, cardType });
  return { status: CREATED, body: view, revision: cardType.revision };
}

function changeCardType(request: BoardRequest): BoardAnswer {
  const { cardType } = cardTypeOf(request);
  const body = bodyOf(request);
  cardType.name = textOf(body, 'name') ?? cardType.name;
  cardType.color = textOf(body, 'color') ?? cardType.color;
  return cardTypeAnswer(request, cardType);
}

function replaceFields(request: BoardRequest): BoardAnswer {
  const { cardType } = cardTypeOf(request);
  cardType.fields = bodyOf(request);
  return cardTypeAnswer(request, cardType);
}

function deleteCardType(request: BoardRequest): BoardAnswer {
  const { board, cardType } = cardTypeOf(request);
  const inUse = request.world.cards.some((card) => card.typeId === cardType.id);
  if (inUse) {
    refuseConflict('card_type_in_use', 'Há cards deste tipo.');
  }
  board.cardTypes = board.cardTypes.filter(
    (candidate) => candidate !== cardType,
  );
  return { status: NO_CONTENT };
}

/** Os handlers das colunas, da lista de cards por coluna e do catálogo de tipos do quadro. */
export const COLUMN_HANDLERS: HandlerTable = {
  'get /boards/{boardId}/cards': listCards,
  'post /boards/{boardId}/columns': addColumn,
  'patch /boards/{boardId}/columns/{columnId}': renameColumn,
  'delete /boards/{boardId}/columns/{columnId}': removeColumn,
  'post /boards/{boardId}/columns/{columnId}/hide': flag('hidden', true),
  'post /boards/{boardId}/columns/{columnId}/show': flag('hidden', false),
  'post /boards/{boardId}/columns/{columnId}/lock': flag('locked', true),
  'post /boards/{boardId}/columns/{columnId}/unlock': flag('locked', false),
  'post /boards/{boardId}/columns/{columnId}/moves': moveColumn,
  'put /boards/{boardId}/columns/{columnId}/wip-limit': setWipLimit,
  'delete /boards/{boardId}/columns/{columnId}/wip-limit': clearWipLimit,
  'post /boards/{boardId}/card-types': createCardType,
  'patch /boards/{boardId}/card-types/{typeId}': changeCardType,
  'put /boards/{boardId}/card-types/{typeId}/fields': replaceFields,
  'delete /boards/{boardId}/card-types/{typeId}': deleteCardType,
};
