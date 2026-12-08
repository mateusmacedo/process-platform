import {
  type BoardAnswer,
  type BoardRequest,
  boardOfPath,
  bodyOf,
  expectRevision,
  type HandlerTable,
  newId,
  refuseConflict,
  refuseInput,
  workspaceOf,
} from './handler';
import type { BoardRecord, LabelRecord } from './records';
import { replaceById } from './replace-by-id';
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

/** O quadro do caminho, já conferida a revisão de `If-Match`. */
function editableBoard(request: BoardRequest): BoardRecord {
  const board = boardOfPath(request);
  expectRevision({ request, current: board.revision });
  return board;
}

interface BoardChange {
  readonly request: BoardRequest;
  /** O quadro já com a mudança do comando, ainda na revisão lida. */
  readonly board: BoardRecord;
}

/** Grava o quadro na revisão seguinte. */
function commitBoard({ request, board }: BoardChange): BoardRecord {
  return request.world.saveBoard({ ...board, revision: board.revision + 1 });
}

function boardAnswer({ request, board }: BoardChange): BoardAnswer {
  return {
    status: OK,
    body: boardView({ world: request.world, board }),
    revision: board.revision,
  };
}

/** Grava o quadro na revisão seguinte e responde com ele. */
function commitBoardAnswer(change: BoardChange): BoardAnswer {
  const saved = commitBoard(change);
  return boardAnswer({ request: change.request, board: saved });
}

function listBoards(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const workspaceId = workspaceOf(request);
  const items = world.boards
    .filter((board) => board.workspaceId === workspaceId)
    .map((board) => boardView({ world, board }));
  return { status: OK, body: { items, nextCursor: null } };
}

function createBoard(request: BoardRequest): BoardAnswer {
  const body = bodyOf(request);
  const board = request.world.seedBoard({
    id: newId('board'),
    name: body.requiredText('name'),
    workspaceId: workspaceOf(request),
    codePrefix: body.text('codePrefix') ?? DEFAULT_CODE_PREFIX,
    columns: [],
  });
  return { ...boardAnswer({ request, board }), status: CREATED };
}

function viewBoard(request: BoardRequest): BoardAnswer {
  const board = boardOfPath(request);
  return {
    status: OK,
    body: boardDetailsView({ world: request.world, board }),
    revision: board.revision,
  };
}

function changeBoard(request: BoardRequest): BoardAnswer {
  const board = editableBoard(request);
  const body = bodyOf(request);
  const changed: BoardRecord = {
    ...board,
    name: body.text('name') ?? board.name,
    codePrefix: body.text('codePrefix') ?? board.codePrefix,
  };
  return commitBoardAnswer({ request, board: changed });
}

function deleteBoard(request: BoardRequest): BoardAnswer {
  const board = editableBoard(request);
  const hasCards = request.world.cards.some(
    (card) => card.boardId === board.id,
  );
  if (hasCards) {
    refuseConflict({
      code: 'board_has_cards',
      message: 'O quadro ainda tem cards.',
    });
  }
  request.world.dropBoard(board.id);
  return { status: NO_CONTENT };
}

function listArchive(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const board = boardOfPath(request);
  const items = world.cards
    .filter((card) => card.boardId === board.id && card.archived !== null)
    .map((card) => cardView({ world, card }));
  return { status: OK, body: { items, nextCursor: null } };
}

function chooseDoneColumn(request: BoardRequest): BoardAnswer {
  const board = editableBoard(request);
  const columnId = bodyOf(request).requiredText('columnId');
  request.world.column({ board, columnId });
  return commitBoardAnswer({
    request,
    board: { ...board, doneColumnId: columnId },
  });
}

function clearDoneColumn(request: BoardRequest): BoardAnswer {
  const board = editableBoard(request);
  return commitBoardAnswer({
    request,
    board: { ...board, doneColumnId: null },
  });
}

function ruleOf(request: BoardRequest): string {
  const { rule } = request.params;
  if (!RULES.has(rule)) {
    refuseInput(`Regra desconhecida: ${rule}.`);
  }
  return rule;
}

function turnRuleOn(request: BoardRequest): BoardAnswer {
  const board = editableBoard(request);
  const rule = ruleOf(request);
  const rules = board.rules.includes(rule)
    ? board.rules
    : [...board.rules, rule];
  return commitBoardAnswer({ request, board: { ...board, rules } });
}

function turnRuleOff(request: BoardRequest): BoardAnswer {
  const board = editableBoard(request);
  const rule = ruleOf(request);
  const rules = board.rules.filter((candidate) => candidate !== rule);
  return commitBoardAnswer({ request, board: { ...board, rules } });
}

function bindLegacy(request: BoardRequest): BoardAnswer {
  const board = editableBoard(request);
  const legacyBindings = bodyOf(request).json;
  return commitBoardAnswer({ request, board: { ...board, legacyBindings } });
}

function unbindLegacy(request: BoardRequest): BoardAnswer {
  const board = editableBoard(request);
  return commitBoardAnswer({
    request,
    board: { ...board, legacyBindings: null },
  });
}

interface LabelPick {
  readonly board: BoardRecord;
  readonly labelId: string;
}

function labelAnswer({ board, labelId }: LabelPick): BoardAnswer {
  const label = board.labels.find((candidate) => candidate.id === labelId);
  const body = { ...label, revision: board.revision };
  return { status: OK, body, revision: board.revision };
}

function createLabel(request: BoardRequest): BoardAnswer {
  const board = editableBoard(request);
  const body = bodyOf(request);
  const label: LabelRecord = {
    id: newId('label'),
    name: body.requiredText('name'),
    color: body.requiredText('color'),
  };
  const saved = commitBoard({
    request,
    board: { ...board, labels: [...board.labels, label] },
  });
  return {
    ...labelAnswer({ board: saved, labelId: label.id }),
    status: CREATED,
  };
}

function labelOf({ board, labelId }: LabelPick): LabelRecord {
  const label = board.labels.find((candidate) => candidate.id === labelId);
  if (label === undefined) {
    refuseInput(`Etiqueta desconhecida: ${labelId}.`);
  }
  return label;
}

function changeLabel(request: BoardRequest): BoardAnswer {
  const board = editableBoard(request);
  const label = labelOf({ board, labelId: request.params.labelId });
  const body = bodyOf(request);
  const changed: LabelRecord = {
    ...label,
    name: body.text('name') ?? label.name,
    color: body.text('color') ?? label.color,
  };
  const labels = replaceById({ list: board.labels, next: changed });
  const saved = commitBoard({ request, board: { ...board, labels } });
  return labelAnswer({ board: saved, labelId: label.id });
}

/** Tira a etiqueta do quadro e dos cards que a usam; os cards ficam na mesma revisão, como no `board`. */
function deleteLabel(request: BoardRequest): BoardAnswer {
  const { world } = request;
  const board = editableBoard(request);
  const label = labelOf({ board, labelId: request.params.labelId });
  const labels = board.labels.filter((candidate) => candidate.id !== label.id);
  for (const card of world.cards) {
    if (card.labelIds.includes(label.id)) {
      const labelIds = card.labelIds.filter((id) => id !== label.id);
      world.saveCard({ ...card, labelIds });
    }
  }
  const saved = commitBoard({ request, board: { ...board, labels } });
  return { status: NO_CONTENT, revision: saved.revision };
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
