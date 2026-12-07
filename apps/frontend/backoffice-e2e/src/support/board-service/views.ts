import type {
  AttachmentRecord,
  BoardRecord,
  CardRecord,
  CardTypeRecord,
  ColumnRecord,
  JsonObject,
} from './records';
import type { BoardWorld } from './world';

function liveCards(world: BoardWorld, boardId: string): CardRecord[] {
  return world.cards.filter(
    (card) => card.boardId === boardId && card.archived === null,
  );
}

export function boardView(world: BoardWorld, board: BoardRecord): JsonObject {
  return {
    id: board.id,
    name: board.name,
    codePrefix: board.codePrefix,
    rules: [...board.rules],
    doneColumnId: board.doneColumnId,
    labels: board.labels.map((label) => ({ ...label })),
    cardCount: liveCards(world, board.id).length,
    legacyBindings: board.legacyBindings,
    revision: board.revision,
  };
}

export interface ColumnViewParams {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly column: ColumnRecord;
}

export function columnView({
  world,
  board,
  column,
}: ColumnViewParams): JsonObject {
  const inColumn = liveCards(world, board.id).filter(
    (card) => card.columnId === column.id,
  );
  return {
    id: column.id,
    name: column.name,
    wip: column.wip === null ? null : { ...column.wip },
    hidden: column.hidden,
    locked: column.locked,
    cardCount: inColumn.length,
    revision: column.revision,
  };
}

export interface CardTypeViewParams {
  readonly world: BoardWorld;
  readonly cardType: CardTypeRecord;
}

export function cardTypeView({
  world,
  cardType,
}: CardTypeViewParams): JsonObject {
  const typed = world.cards.filter(
    (card) => card.typeId === cardType.id && card.archived === null,
  );
  return {
    id: cardType.id,
    name: cardType.name,
    color: cardType.color,
    fields: cardType.fields,
    cardCount: typed.length,
    revision: cardType.revision,
  };
}

export function boardDetailsView(
  world: BoardWorld,
  board: BoardRecord,
): JsonObject {
  const columns = board.columns.map((column) =>
    columnView({ world, board, column }),
  );
  const cardTypes = board.cardTypes.map((cardType) =>
    cardTypeView({ world, cardType }),
  );
  return { ...boardView(world, board), columns, cardTypes };
}

function childrenOf(world: BoardWorld, card: CardRecord): JsonObject {
  const board = world.boardOf(card);
  const children = world.cards.filter(
    (candidate) =>
      candidate.parentId === card.id && candidate.archived === null,
  );
  const done = children.filter(
    (child) =>
      board.doneColumnId !== null && child.columnId === board.doneColumnId,
  );
  return { total: children.length, done: done.length };
}

export function cardView(world: BoardWorld, card: CardRecord): JsonObject {
  const board = world.boardOf(card);
  const attachments = world.attachments.filter(
    (attachment) => attachment.cardId === card.id,
  );
  return {
    id: card.id,
    boardId: card.boardId,
    columnId: card.columnId,
    number: card.number,
    code: `${board.codePrefix}-${card.number}`,
    title: card.title,
    description: card.description,
    typeId: card.typeId,
    fields: { ...card.fields },
    labelIds: [...card.labelIds],
    dueDate: card.dueDate,
    dueDone: card.dueDone,
    checklist: card.checklist.map((item) => ({ ...item })),
    assigneeId: card.assigneeId,
    attachmentCount: attachments.length,
    parentId: card.parentId,
    blockedBy: [...card.blockedBy],
    relatedCardIds: [...card.relatedCardIds],
    children: childrenOf(world, card),
    archived: card.archived === null ? null : { ...card.archived },
    legacyProcess: card.legacyProcess,
    legacyStepOf: card.legacyStepOf,
    revision: card.revision,
  };
}

export function attachmentView(attachment: AttachmentRecord): JsonObject {
  return {
    id: attachment.id,
    cardId: attachment.cardId,
    name: attachment.name,
    kind: attachment.kind,
    mediaType: attachment.mediaType,
    size: attachment.size,
    url: attachment.url,
    addedBy: attachment.addedBy,
    addedAt: attachment.addedAt,
  };
}

export function relationView(
  world: BoardWorld,
  related: CardRecord,
): JsonObject {
  const board = world.boardOf(related);
  return {
    cardId: related.id,
    code: `${board.codePrefix}-${related.number}`,
    title: related.title,
    boardId: board.id,
    boardName: board.name,
    archived: related.archived !== null,
  };
}
