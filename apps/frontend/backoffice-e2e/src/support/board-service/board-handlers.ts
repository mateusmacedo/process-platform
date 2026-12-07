import {
  type BoardAnswer,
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
import type { BoardRecord, JsonObject, LabelRecord } from './records';
import { boardDetailsView, boardView, cardView } from './views';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;
const DEFAULT_CODE_PREFIX = 'QD';
const RULES = new Set([
  'parentWaitsChildren',
  'parentFollowsChildren',
  'doneWaitsProcess',
  'processEndMovesCard',
  'doneWaitsBlockers',
  'childInherits',
]);

function boardOf(request: BoardRequest): BoardRecord {
  return request.world.board(workspaceOf(request), request.params.boardId);
}

function changed(board: BoardRecord): number {
  board.revision += 1;
  return board.revision;
}

function boardAnswer(request: BoardRequest, board: BoardRecord): BoardAnswer {
  return {
    status: OK,
    body: boardView(request.world, board),
    revision: board.revision,
  };
}

function listBoards(request: BoardRequest): BoardAnswer {
  const workspaceId = workspaceOf(request);
  const items = request.world.boards
    .filter((board) => board.workspaceId === workspaceId)
    .map((board) => boardView(request.world, board));
  return { status: OK, body: { items, nextCursor: null } };
}

function createBoard(request: BoardRequest): BoardAnswer {
  const body = bodyOf(request);
  const board = request.world.seedBoard({
    id: newId('board'),
    name: requiredText(body, 'name'),
    workspaceId: workspaceOf(request),
    codePrefix: textOf(body, 'codePrefix') ?? DEFAULT_CODE_PREFIX,
    columns: [],
  });
  return { ...boardAnswer(request, board), status: CREATED };
}

function viewBoard(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  return {
    status: OK,
    body: boardDetailsView(request.world, board),
    revision: board.revision,
  };
}

function changeBoard(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  const body = bodyOf(request);
  board.name = textOf(body, 'name') ?? board.name;
  board.codePrefix = textOf(body, 'codePrefix') ?? board.codePrefix;
  changed(board);
  return boardAnswer(request, board);
}

function deleteBoard(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  const hasCards = request.world.cards.some(
    (card) => card.boardId === board.id,
  );
  if (hasCards) {
    refuseConflict('board_has_cards', 'O quadro ainda tem cards.');
  }
  request.world.dropBoard(board.id);
  return { status: NO_CONTENT };
}

function listArchive(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  const items = request.world.cards
    .filter((card) => card.boardId === board.id && card.archived !== null)
    .map((card) => cardView(request.world, card));
  return { status: OK, body: { items, nextCursor: null } };
}

function chooseDoneColumn(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  const columnId = requiredText(bodyOf(request), 'columnId');
  request.world.column(board, columnId);
  board.doneColumnId = columnId;
  changed(board);
  return boardAnswer(request, board);
}

function clearDoneColumn(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  board.doneColumnId = null;
  changed(board);
  return boardAnswer(request, board);
}

function ruleOf(request: BoardRequest): string {
  const { rule } = request.params;
  if (!RULES.has(rule)) {
    refuseInput(`Regra desconhecida: ${rule}.`);
  }
  return rule;
}

function turnRuleOn(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  const rule = ruleOf(request);
  if (!board.rules.includes(rule)) {
    board.rules.push(rule);
  }
  changed(board);
  return boardAnswer(request, board);
}

function turnRuleOff(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  const rule = ruleOf(request);
  board.rules = board.rules.filter((candidate) => candidate !== rule);
  changed(board);
  return boardAnswer(request, board);
}

function bindLegacy(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  board.legacyBindings = bodyOf(request);
  changed(board);
  return boardAnswer(request, board);
}

function unbindLegacy(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  board.legacyBindings = null;
  changed(board);
  return boardAnswer(request, board);
}

function labelAnswer(board: BoardRecord, labelId: string): BoardAnswer {
  const label = board.labels.find((candidate) => candidate.id === labelId);
  const body: JsonObject = { ...label, revision: board.revision };
  return { status: OK, body, revision: board.revision };
}

function createLabel(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  const body = bodyOf(request);
  const id = newId('label');
  board.labels.push({
    id,
    name: requiredText(body, 'name'),
    color: requiredText(body, 'color'),
  });
  changed(board);
  return { ...labelAnswer(board, id), status: CREATED };
}

function labelOf(board: BoardRecord, labelId: string): LabelRecord {
  const label = board.labels.find((candidate) => candidate.id === labelId);
  if (label === undefined) {
    refuseInput(`Etiqueta desconhecida: ${labelId}.`);
  }
  return label;
}

function changeLabel(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  const label = labelOf(board, request.params.labelId);
  const body = bodyOf(request);
  label.name = textOf(body, 'name') ?? label.name;
  label.color = textOf(body, 'color') ?? label.color;
  changed(board);
  return labelAnswer(board, label.id);
}

function deleteLabel(request: BoardRequest): BoardAnswer {
  const board = boardOf(request);
  expectRevision(request, board.revision);
  const label = labelOf(board, request.params.labelId);
  board.labels = board.labels.filter((candidate) => candidate !== label);
  for (const card of request.world.cards) {
    card.labelIds = card.labelIds.filter((id) => id !== label.id);
  }
  return { status: NO_CONTENT, revision: changed(board) };
}

/** Os handlers do quadro: lista, criação, leitura, renomeação, arquivo, conclusão, regras, etiquetas e vínculos. */
export const BOARD_HANDLERS: HandlerTable = {
  'get /boards': listBoards,
  'post /boards': createBoard,
  'get /boards/{boardId}': viewBoard,
  'patch /boards/{boardId}': changeBoard,
  'delete /boards/{boardId}': deleteBoard,
  'get /boards/{boardId}/archive': listArchive,
  'put /boards/{boardId}/done-column': chooseDoneColumn,
  'delete /boards/{boardId}/done-column': clearDoneColumn,
  'put /boards/{boardId}/rules/{rule}': turnRuleOn,
  'delete /boards/{boardId}/rules/{rule}': turnRuleOff,
  'put /boards/{boardId}/legacy-bindings': bindLegacy,
  'delete /boards/{boardId}/legacy-bindings': unbindLegacy,
  'post /boards/{boardId}/labels': createLabel,
  'patch /boards/{boardId}/labels/{labelId}': changeLabel,
  'delete /boards/{boardId}/labels/{labelId}': deleteLabel,
};
