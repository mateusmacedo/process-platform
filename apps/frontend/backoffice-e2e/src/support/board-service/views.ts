import type {
  AttachmentRecord,
  BindingRecord,
  BindingTriggerRecord,
  BoardRecord,
  CapacityWaitRecord,
  CardRecord,
  CardTypeRecord,
  ColumnRecord,
  JsonObject,
} from './records';
import type { BoardWorld } from './world';

export interface BoardViewParams {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
}

export interface ColumnViewParams {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly column: ColumnRecord;
}

export interface CardTypeViewParams {
  readonly world: BoardWorld;
  readonly cardType: CardTypeRecord;
}

export interface CardViewParams {
  readonly world: BoardWorld;
  readonly card: CardRecord;
  /** Verdadeiro só na resposta do pedido que reservou a execução, como o `board` responde. */
  readonly startPending?: boolean;
}

function liveCards({ world, board }: BoardViewParams): CardRecord[] {
  return world.cards.filter(
    (card) => card.boardId === board.id && card.archived === null,
  );
}

export function boardView({ world, board }: BoardViewParams): JsonObject {
  return {
    id: board.id,
    name: board.name,
    codePrefix: board.codePrefix,
    rules: [...board.rules],
    doneColumnId: board.doneColumnId,
    labels: board.labels.map((label) => ({ ...label })),
    cardCount: liveCards({ world, board }).length,
    revision: board.revision,
  };
}

export function columnView({
  world,
  board,
  column,
}: ColumnViewParams): JsonObject {
  const inColumn = liveCards({ world, board }).filter(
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

export function boardDetailsView({
  world,
  board,
}: BoardViewParams): JsonObject {
  const columns = board.columns.map((column) =>
    columnView({ world, board, column }),
  );
  const cardTypes = board.cardTypes.map((cardType) =>
    cardTypeView({ world, cardType }),
  );
  return { ...boardView({ world, board }), columns, cardTypes };
}

function childrenSummary({ world, card }: CardViewParams): JsonObject {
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

/** A espera por vaga como o `CardResponse` a traz: sem a ordem de chegada, que é da fila. */
function capacityWaitView(wait: CapacityWaitRecord | null): JsonObject | null {
  if (wait === null) {
    return null;
  }
  return {
    columnId: wait.columnId,
    milestone: wait.milestone,
    runId: wait.runId,
    since: wait.since,
    deadline: wait.deadline,
    state: wait.state,
  };
}

export function cardView({
  world,
  card,
  startPending = false,
}: CardViewParams): JsonObject {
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
    children: childrenSummary({ world, card }),
    archived: card.archived === null ? null : { ...card.archived },
    runId: card.run?.runId ?? null,
    startPending: startPending && card.run !== null,
    delegatedTaskId: card.delegatedTaskId,
    capacityWait: capacityWaitView(card.capacityWait),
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

/** O card do outro lado de uma relação, com o quadro em que ele mora. */
export function relationView({ world, card }: CardViewParams): JsonObject {
  const board = world.boardOf(card);
  return {
    cardId: card.id,
    code: `${board.codePrefix}-${card.number}`,
    title: card.title,
    boardId: board.id,
    boardName: board.name,
    archived: card.archived !== null,
  };
}

/** O gatilho no formato do `TriggerResponse`: `startNodeId` e `starts` faltam quando não se aplicam. */
function triggerView(trigger: BindingTriggerRecord): JsonObject {
  const { kind, columnId, cardTypeMatch, cardTypeId } = trigger;
  const { startNodeId, starts } = trigger;
  const byEvent = kind === 'event';
  return {
    kind,
    event: byEvent ? 'process.startOccurred' : 'card.enteredColumn',
    origin: byEvent ? 'system' : 'human',
    columnId,
    cardTypeMatch,
    cardTypeId,
    ...(startNodeId === undefined ? {} : { startNodeId }),
    ...(starts === undefined
      ? {}
      : { starts: starts.map((start) => ({ ...start })) }),
  };
}

/** O vínculo como o `board` o devolve: o gatilho, o processo, os marcos, as colunas protegidas e se está em uso. */
export function bindingView(binding: BindingRecord): JsonObject {
  return {
    bindingKey: binding.bindingKey,
    version: binding.version,
    trigger: triggerView(binding.trigger),
    processId: binding.processId,
    processVersion: binding.processVersion,
    milestones: binding.milestones.map((milestone) => ({ ...milestone })),
    guardedColumnIds: [...binding.guardedColumnIds],
    manualColumnChangesDuringRun: binding.manualColumnChangesDuringRun,
    onAutomatedMoveAtCapacity: binding.onAutomatedMoveAtCapacity,
    activatedBy: binding.activatedBy,
    activatedAt: binding.activatedAt,
    active: binding.active,
  };
}
