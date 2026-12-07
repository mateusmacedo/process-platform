import {
  type BoardAnswer,
  type BoardRequest,
  bodyOf,
  expectRevision,
  type HandlerTable,
  newId,
  refuseConflict,
  requiredText,
  textOf,
  workspaceOf,
} from './handler';
import type {
  BoardRecord,
  CardRecord,
  ColumnRecord,
  JsonObject,
} from './records';
import { cardView } from './views';
import type { BoardWorld } from './world';

const OK = 200;
const CREATED = 201;
const POSITION_GAP = 1;

/** O card do pedido, já conferida a revisão de `If-Match`. */
export function cardOf(request: BoardRequest): CardRecord {
  const card = request.world.card(workspaceOf(request), request.params.cardId);
  expectRevision(request, card.revision);
  return card;
}

/** A resposta com o card na revisão nova, depois de um comando que o mudou. */
export function cardAnswer(
  request: BoardRequest,
  card: CardRecord,
): BoardAnswer {
  card.revision += 1;
  return {
    status: OK,
    body: cardView(request.world, card),
    revision: card.revision,
  };
}

interface Arrival {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly column: ColumnRecord;
  /** O card que chega; fora dele, a coluna conta só os que já estão lá. */
  readonly card?: CardRecord;
}

/** Recusa a entrada na coluna travada ou no limite rígido cheio, como o `board` faz no movimento e na criação. */
function admit({ world, board, column, card }: Arrival): void {
  if (column.locked) {
    refuseConflict('column_locked', 'A coluna está travada.');
  }
  const others = world
    .columnCards(board, column.id)
    .filter((candidate) => candidate !== card);
  if (column.wip?.strict === true && others.length >= column.wip.limit) {
    refuseConflict('column_wip_limit', 'A coluna chegou ao limite.');
  }
}

interface Barrier {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly card: CardRecord;
}

function isDone(board: BoardRecord, card: CardRecord): boolean {
  return board.doneColumnId !== null && card.columnId === board.doneColumnId;
}

function hasPendingBlocker({ world, board, card }: Barrier): boolean {
  for (const blockerId of card.blockedBy) {
    const blocker = world.cards.find((candidate) => candidate.id === blockerId);
    const pending =
      blocker !== undefined &&
      blocker.archived === null &&
      !isDone(board, blocker);
    if (pending) {
      return true;
    }
  }
  return false;
}

function hasPendingChild({ world, board, card }: Barrier): boolean {
  for (const child of world.childrenOf(card.id)) {
    if (child.archived === null && !isDone(board, child)) {
      return true;
    }
  }
  return false;
}

/** As barreiras da coluna de conclusão: `doneWaitsBlockers` e `parentWaitsChildren` (`409 card_blocked`). */
function holdAtDone(barrier: Barrier): void {
  const { rules } = barrier.board;
  if (rules.includes('doneWaitsBlockers') && hasPendingBlocker(barrier)) {
    refuseConflict('card_blocked', 'O card espera as dependências.');
  }
  if (rules.includes('parentWaitsChildren') && hasPendingChild(barrier)) {
    refuseConflict('card_blocked', 'O card espera os filhos.');
  }
}

interface Placement {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly columnId: string;
  readonly beforeCardId?: string;
  readonly card?: CardRecord;
}

/** A posição no fim da coluna, ou logo antes de `beforeCardId`. */
function positionIn({
  world,
  board,
  columnId,
  beforeCardId,
  card,
}: Placement): number {
  const cards = world
    .columnCards(board, columnId)
    .filter((candidate) => candidate !== card);
  const beforeIndex = cards.findIndex(
    (candidate) => candidate.id === beforeCardId,
  );
  if (beforeIndex < 0) {
    const last = cards.at(-1);
    return last === undefined ? POSITION_GAP : last.position + POSITION_GAP;
  }
  const before = cards[beforeIndex];
  const previous = cards[beforeIndex - 1];
  const floor =
    previous === undefined ? before.position - POSITION_GAP : previous.position;
  return (floor + before.position) / 2;
}

interface NewCard {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly columnId: string;
  readonly title: string;
  readonly parent?: CardRecord;
}

/** Cria o card no fim da coluna, com o número seguinte do quadro e, com `childInherits`, as etiquetas do pai. */
export function placeNewCard({
  world,
  board,
  columnId,
  title,
  parent,
}: NewCard): CardRecord {
  const number = board.nextNumber;
  board.nextNumber += 1;
  const inherits =
    parent !== undefined && board.rules.includes('childInherits');
  const card: CardRecord = {
    id: newId('card'),
    boardId: board.id,
    columnId,
    number,
    title,
    description: '',
    typeId: null,
    fields: {},
    labelIds: inherits ? [...parent.labelIds] : [],
    dueDate: null,
    dueDone: false,
    checklist: [],
    assigneeId: null,
    parentId: parent?.id ?? null,
    blockedBy: [],
    relatedCardIds: [],
    archived: null,
    legacyProcess: null,
    legacyStepOf: null,
    revision: 1,
    position: positionIn({ world, board, columnId }),
  };
  world.cards.push(card);
  world.recordActivity({
    card,
    type: 'card.created.v1',
    body: { columnId, title },
  });
  return card;
}

function createCard(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const board = world.board(workspaceOf(request), request.params.boardId);
  const body = bodyOf(request);
  const column = world.column(board, requiredText(body, 'columnId'));
  admit({ world, board, column });
  const parentId = textOf(body, 'parentId');
  const parent =
    parentId === undefined
      ? undefined
      : world.card(workspaceOf(request), parentId);
  const card = placeNewCard({
    world,
    board,
    columnId: column.id,
    title: requiredText(body, 'title'),
    parent,
  });
  card.description = textOf(body, 'description') ?? '';
  return {
    status: CREATED,
    body: cardView(world, card),
    revision: card.revision,
  };
}

function viewCard(request: BoardRequest): BoardAnswer {
  const card = request.world.card(workspaceOf(request), request.params.cardId);
  return {
    status: OK,
    body: cardView(request.world, card),
    revision: card.revision,
  };
}

function mergeFields(card: CardRecord, changes: JsonObject): void {
  for (const [name, value] of Object.entries(changes)) {
    if (value === null) {
      delete card.fields[name];
    } else {
      card.fields[name] = value;
    }
  }
}

function editCard(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const body = bodyOf(request);
  const title = textOf(body, 'title');
  if (title !== undefined && title !== card.title) {
    card.title = title;
    request.world.recordActivity({
      card,
      type: 'card.retitled.v1',
      body: { title },
    });
  }
  const description = textOf(body, 'description');
  if (description !== undefined) {
    card.description = description;
  }
  if (typeof body.fields === 'object' && body.fields !== null) {
    mergeFields(card, body.fields as JsonObject);
  }
  return cardAnswer(request, card);
}

function moveCard(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const card = cardOf(request);
  const board = world.boardOf(card);
  const body = bodyOf(request);
  const column = world.column(board, requiredText(body, 'columnId'));
  const fromColumnId = card.columnId;
  if (column.id !== fromColumnId) {
    if (world.column(board, fromColumnId).locked) {
      refuseConflict('column_locked', 'A coluna está travada.');
    }
    admit({ world, board, column, card });
    if (column.id === board.doneColumnId) {
      holdAtDone({ world, board, card });
    }
  }
  const beforeCardId = textOf(body, 'beforeCardId');
  card.position = positionIn({
    world,
    board,
    columnId: column.id,
    beforeCardId,
    card,
  });
  card.columnId = column.id;
  world.recordActivity({
    card,
    type: 'card.moved.v1',
    body: { fromColumnId, toColumnId: column.id },
  });
  return cardAnswer(request, card);
}

/** Os handlers do card: criação, leitura, edição e movimento. */
export const CARD_HANDLERS: HandlerTable = {
  'post /boards/{boardId}/cards': createCard,
  'get /cards/{cardId}': viewCard,
  'patch /cards/{cardId}': editCard,
  'post /cards/{cardId}/moves': moveCard,
};
