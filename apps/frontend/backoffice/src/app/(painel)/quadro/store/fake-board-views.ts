import type {
  BoardSummary,
  CardData,
  CardTypeData,
  ColumnData,
} from '@/shared/api/board-contract';

import {
  activeCards,
  boardCards,
  type CardOnBoardParams,
  childrenOf,
  type FakeBoard,
  type FakeCardType,
  type FakeColumn,
} from './fake-board-records';

export function summaryOf(board: FakeBoard): BoardSummary {
  let cardCount = 0;
  for (const column of board.columns) {
    cardCount += activeCards(column).length;
  }
  return {
    id: board.id,
    name: board.name,
    codePrefix: board.codePrefix,
    rules: board.rules,
    doneColumnId: board.doneColumnId,
    labels: board.labels,
    cardCount,
    revision: board.revision,
  };
}

export function columnOf(column: FakeColumn): ColumnData {
  return {
    id: column.id,
    name: column.name,
    wip: column.wip,
    hidden: column.hidden,
    locked: column.locked,
    cardCount: activeCards(column).length,
    revision: column.revision,
  };
}

export interface CardTypeOfParams {
  readonly board: FakeBoard;
  readonly type: FakeCardType;
}

/** O tipo com a contagem dos cards dele, contando os arquivados, como o serviço faz. */
export function cardTypeOf({ board, type }: CardTypeOfParams): CardTypeData {
  const cardCount = boardCards(board).filter(
    (card) => card.typeId === type.id,
  ).length;
  return {
    id: type.id,
    name: type.name,
    color: type.color,
    fields: type.fields,
    cardCount,
    revision: type.revision,
  };
}

export function cardOf({ board, card }: CardOnBoardParams): CardData {
  const children = childrenOf({ board, card });
  const done = children.filter(
    (child) => child.columnId === board.doneColumnId,
  );
  return {
    id: card.id,
    boardId: board.id,
    columnId: card.columnId,
    number: card.number,
    code: `${board.codePrefix}-${card.number}`,
    title: card.title,
    description: card.description,
    typeId: card.typeId,
    fields: card.fields,
    labelIds: card.labelIds,
    dueDate: card.dueDate,
    dueDone: card.dueDone,
    checklist: card.checklist,
    assigneeId: card.assigneeId,
    attachmentCount: card.attachments.length,
    parentId: card.parentId,
    blockedBy: card.blockedBy,
    relatedCardIds: card.relatedCardIds,
    children: { total: children.length, done: done.length },
    archived: card.archived,
    runId: card.runId,
    startPending: card.startPending,
    delegatedTaskId: card.delegatedTaskId,
    capacityWait: card.capacityWait,
    revision: card.revision,
  };
}
