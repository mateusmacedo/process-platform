import {
  type BoardAnswer,
  type BoardHandler,
  type BoardRequest,
  boardOfPath,
  bodyOf,
  expectRevision,
  type HandlerTable,
  newId,
  refuseConflict,
  refuseInput,
} from './handler';
import type { BoardRecord, CardTypeRecord, ColumnRecord } from './records';
import { replaceById } from './replace-by-id';
import { cardTypeView, cardView, columnView } from './views';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;

interface OnColumn {
  readonly board: BoardRecord;
  readonly column: ColumnRecord;
}

/** A coluna do caminho e o quadro dela, já conferida a revisão da coluna em `If-Match`. */
function columnOf(request: BoardRequest): OnColumn {
  const board = boardOfPath(request);
  const column = request.world.column({
    board,
    columnId: request.params.columnId,
  });
  expectRevision({ request, current: column.revision });
  return { board, column };
}

interface ColumnChange extends OnColumn {
  readonly request: BoardRequest;
}

/** Grava a coluna na revisão seguinte, dentro do quadro (que não muda de revisão), e responde com ela. */
function commitColumn({ request, board, column }: ColumnChange): BoardAnswer {
  const saved: ColumnRecord = { ...column, revision: column.revision + 1 };
  const columns = replaceById({ list: board.columns, next: saved });
  const savedBoard = request.world.saveBoard({ ...board, columns });
  const body = columnView({
    world: request.world,
    board: savedBoard,
    column: saved,
  });
  return { status: OK, body, revision: saved.revision };
}

function listCards(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const board = boardOfPath(request);
  const columnId = request.query.get('columnId') ?? '';
  const search = (request.query.get('query') ?? '').toLowerCase();
  const items = world
    .columnCards({ board, columnId })
    .filter((card) => card.title.toLowerCase().includes(search))
    .map((card) => cardView({ world, card }));
  return { status: OK, body: { items, nextCursor: null } };
}

function addColumn(request: BoardRequest): BoardAnswer {
  const board = boardOfPath(request);
  const column: ColumnRecord = {
    id: newId('column'),
    name: bodyOf(request).requiredText('name'),
    wip: null,
    hidden: false,
    locked: false,
    revision: 1,
  };
  const saved = request.world.saveBoard({
    ...board,
    columns: [...board.columns, column],
  });
  const body = columnView({ world: request.world, board: saved, column });
  return { status: CREATED, body, revision: column.revision };
}

function renameColumn(request: BoardRequest): BoardAnswer {
  const { board, column } = columnOf(request);
  const name = bodyOf(request).text('name') ?? column.name;
  return commitColumn({ request, board, column: { ...column, name } });
}

function removeColumn(request: BoardRequest): BoardAnswer {
  const { board, column } = columnOf(request);
  const hasCards = request.world.cards.some(
    (card) => card.boardId === board.id && card.columnId === column.id,
  );
  if (hasCards) {
    refuseConflict({
      code: 'column_has_cards',
      message: 'A coluna ainda tem cards.',
    });
  }
  const columns = board.columns.filter(
    (candidate) => candidate.id !== column.id,
  );
  const doneColumnId =
    board.doneColumnId === column.id ? null : board.doneColumnId;
  request.world.saveBoard({ ...board, columns, doneColumnId });
  return { status: NO_CONTENT };
}

interface ColumnFlag {
  readonly name: 'hidden' | 'locked';
  readonly value: boolean;
}

function flag({ name, value }: ColumnFlag): BoardHandler {
  return (request) => {
    const { board, column } = columnOf(request);
    const flagged: ColumnRecord = { ...column, [name]: value };
    return commitColumn({ request, board, column: flagged });
  };
}

function moveColumn(request: BoardRequest): BoardAnswer {
  const { board, column } = columnOf(request);
  const index = bodyOf(request).json.index;
  if (typeof index !== 'number' || index < 0) {
    refuseInput('O índice da coluna é obrigatório.');
  }
  const others = board.columns.filter(
    (candidate) => candidate.id !== column.id,
  );
  const target = Math.min(index, others.length);
  const columns = [...others.slice(0, target), column, ...others.slice(target)];
  return commitColumn({ request, board: { ...board, columns }, column });
}

function setWipLimit(request: BoardRequest): BoardAnswer {
  const { board, column } = columnOf(request);
  const body = bodyOf(request).json;
  const limit = body.limit;
  if (typeof limit !== 'number' || limit < 1) {
    refuseInput('O limite precisa ser maior que zero.');
  }
  const wip = { limit, strict: body.strict === true };
  return commitColumn({ request, board, column: { ...column, wip } });
}

function clearWipLimit(request: BoardRequest): BoardAnswer {
  const { board, column } = columnOf(request);
  return commitColumn({ request, board, column: { ...column, wip: null } });
}

interface OnCardType {
  readonly board: BoardRecord;
  readonly cardType: CardTypeRecord;
}

/** O tipo de card do caminho e o quadro dele, já conferida a revisão do tipo em `If-Match`. */
function cardTypeOf(request: BoardRequest): OnCardType {
  const board = boardOfPath(request);
  const cardType = board.cardTypes.find(
    (candidate) => candidate.id === request.params.typeId,
  );
  if (cardType === undefined) {
    refuseInput(`Tipo desconhecido: ${request.params.typeId}.`);
  }
  expectRevision({ request, current: cardType.revision });
  return { board, cardType };
}

interface CardTypeChange extends OnCardType {
  readonly request: BoardRequest;
}

/** Grava o tipo na revisão seguinte, dentro do quadro (que não muda de revisão), e responde com ele. */
function commitCardType({
  request,
  board,
  cardType,
}: CardTypeChange): BoardAnswer {
  const saved: CardTypeRecord = {
    ...cardType,
    revision: cardType.revision + 1,
  };
  const cardTypes = replaceById({ list: board.cardTypes, next: saved });
  request.world.saveBoard({ ...board, cardTypes });
  const body = cardTypeView({ world: request.world, cardType: saved });
  return { status: OK, body, revision: saved.revision };
}

function createCardType(request: BoardRequest): BoardAnswer {
  const board = boardOfPath(request);
  const body = bodyOf(request);
  const cardType: CardTypeRecord = {
    id: newId('type'),
    name: body.requiredText('name'),
    color: body.requiredText('color'),
    fields: body.object('fields') ?? {},
    revision: 1,
  };
  request.world.saveBoard({
    ...board,
    cardTypes: [...board.cardTypes, cardType],
  });
  const view = cardTypeView({ world: request.world, cardType });
  return { status: CREATED, body: view, revision: cardType.revision };
}

function changeCardType(request: BoardRequest): BoardAnswer {
  const { board, cardType } = cardTypeOf(request);
  const body = bodyOf(request);
  const changed: CardTypeRecord = {
    ...cardType,
    name: body.text('name') ?? cardType.name,
    color: body.text('color') ?? cardType.color,
  };
  return commitCardType({ request, board, cardType: changed });
}

function replaceFields(request: BoardRequest): BoardAnswer {
  const { board, cardType } = cardTypeOf(request);
  const fields = bodyOf(request).json;
  return commitCardType({ request, board, cardType: { ...cardType, fields } });
}

function deleteCardType(request: BoardRequest): BoardAnswer {
  const { board, cardType } = cardTypeOf(request);
  const inUse = request.world.cards.some((card) => card.typeId === cardType.id);
  if (inUse) {
    refuseConflict({
      code: 'card_type_in_use',
      message: 'Há cards deste tipo.',
    });
  }
  const cardTypes = board.cardTypes.filter(
    (candidate) => candidate.id !== cardType.id,
  );
  request.world.saveBoard({ ...board, cardTypes });
  return { status: NO_CONTENT };
}

/** Os handlers das colunas, da lista de cards por coluna e do catálogo de tipos do quadro. */
export const COLUMN_HANDLERS: HandlerTable = {
  'get /boards/{boardId}/cards': listCards,
  'post /boards/{boardId}/columns': addColumn,
  'patch /boards/{boardId}/columns/{columnId}': renameColumn,
  'delete /boards/{boardId}/columns/{columnId}': removeColumn,
  'post /boards/{boardId}/columns/{columnId}/hide': flag({
    name: 'hidden',
    value: true,
  }),
  'post /boards/{boardId}/columns/{columnId}/show': flag({
    name: 'hidden',
    value: false,
  }),
  'post /boards/{boardId}/columns/{columnId}/lock': flag({
    name: 'locked',
    value: true,
  }),
  'post /boards/{boardId}/columns/{columnId}/unlock': flag({
    name: 'locked',
    value: false,
  }),
  'post /boards/{boardId}/columns/{columnId}/moves': moveColumn,
  'put /boards/{boardId}/columns/{columnId}/wip-limit': setWipLimit,
  'delete /boards/{boardId}/columns/{columnId}/wip-limit': clearWipLimit,
  'post /boards/{boardId}/card-types': createCardType,
  'patch /boards/{boardId}/card-types/{typeId}': changeCardType,
  'put /boards/{boardId}/card-types/{typeId}/fields': replaceFields,
  'delete /boards/{boardId}/card-types/{typeId}': deleteCardType,
};
