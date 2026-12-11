import { admit, admitMove, placeNewCard, positionIn } from './card-placement';
import {
  startReservedRun,
  triggeredBinding,
  withReservedRun,
} from './card-runs';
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
import type {
  BindingRecord,
  BoardRecord,
  CardRecord,
  ColumnRecord,
  JsonObject,
} from './records';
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
  /** O comando reservou uma execução para o card agora. */
  readonly startPending?: boolean;
}

/** Grava o card na revisão seguinte e responde com ele, depois de um comando que o mudou. */
export function commitCard({
  request,
  card,
  startPending = false,
}: CardChange): BoardAnswer {
  const saved = request.world.saveCard({
    ...card,
    revision: card.revision + 1,
  });
  return {
    status: OK,
    body: cardView({ world: request.world, card: saved, startPending }),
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

interface MoveEffects {
  readonly world: BoardRequest['world'];
  readonly board: BoardRecord;
  readonly column: ColumnRecord;
  /** O card já gravado na coluna nova. */
  readonly card: CardRecord;
  /** O vínculo que a entrada na coluna acionou. */
  readonly binding?: BindingRecord;
}

/**
 * O que o `board` faz depois de gravar o movimento: pede ao `run` o início da execução reservada e, com o card filho
 * na conclusão, pede ao `task` a conclusão da etapa que ele executa.
 */
function afterMove({ world, board, column, card, binding }: MoveEffects) {
  if (binding !== undefined) {
    startReservedRun({ world, card, binding, trigger: 'column' });
  }
  const childAtDone =
    card.delegatedTaskId !== null && column.id === board.doneColumnId;
  if (childAtDone && card.delegatedTaskId !== null) {
    world.execution.completeByChild(card.delegatedTaskId);
  }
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
  const changesColumn = column.id !== card.columnId;
  const binding = changesColumn
    ? triggeredBinding({ board, card, column })
    : undefined;
  world.recordActivity({
    card,
    type: 'card.moved.v1',
    body: { fromColumnId: card.columnId, toColumnId: column.id },
  });
  const moved: CardRecord = { ...card, position, columnId: column.id };
  const placed =
    binding === undefined ? moved : withReservedRun({ card: moved, binding });
  const answer = commitCard({
    request,
    card: placed,
    startPending: binding !== undefined,
  });
  if (changesColumn) {
    const saved = world.card({
      workspaceId: board.workspaceId,
      cardId: card.id,
    });
    afterMove({ world, board, column, card: saved, binding });
  }
  return answer;
}

/** Os handlers do card: criação, leitura, edição e movimento. */
export const CARD_HANDLERS: HandlerTable = {
  'post /boards/{boardId}/cards': createCard,
  'get /cards/{cardId}': viewCard,
  'patch /cards/{cardId}': editCard,
  'post /cards/{cardId}/moves': moveCard,
};
