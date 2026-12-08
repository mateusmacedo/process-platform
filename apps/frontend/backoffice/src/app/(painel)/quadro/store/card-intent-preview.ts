import { type Board, type BoardCard, findCard } from '../model/board';
import type { CardFieldValue } from '../model/card-field-types';
import type { BoardIntent, FieldChanges } from './board-intents';
import { withCardPlaced } from './service-cards';

type MoveCardIntent = Extract<BoardIntent, { kind: 'move-card' }>;
type EditCardIntent = Extract<BoardIntent, { kind: 'edit-card' }>;
type CardLabelIntent = Extract<BoardIntent, { kind: 'card-label' }>;
type CheckItemIntent = Extract<BoardIntent, { kind: 'check-item' }>;
type SetCardTypeIntent = Extract<BoardIntent, { kind: 'set-card-type' }>;

export interface IntentOnBoardParams<T> {
  readonly board: Board;
  readonly intent: T;
}

function previewMove({
  board,
  intent,
}: IntentOnBoardParams<MoveCardIntent>): Board {
  const found = findCard({ lanes: board.lanes, cardId: intent.cardId });
  if (!found) {
    return board;
  }
  return withCardPlaced({
    board,
    card: found.card,
    laneId: intent.columnId,
    placement:
      intent.beforeCardId === undefined
        ? { kind: 'end' }
        : { kind: 'before', cardId: intent.beforeCardId },
  });
}

interface PreviewCardParams {
  readonly board: Board;
  readonly cardId: string;
  readonly change: (card: BoardCard) => BoardCard;
}

/** O quadro com o card mudado no lugar dele; o card que não está na tela fica como está. */
function previewCard({ board, cardId, change }: PreviewCardParams): Board {
  const found = findCard({ lanes: board.lanes, cardId });
  if (!found) {
    return board;
  }
  return withCardPlaced({
    board,
    card: change(found.card),
    laneId: found.lane.id,
    placement: { kind: 'keep' },
  });
}

type FieldValues = Readonly<Record<string, CardFieldValue>>;

interface ChangedFieldsParams {
  readonly current: FieldValues;
  readonly changes: FieldChanges;
}

/** Os valores dos campos com as mudanças pedidas; `null` tira o valor. */
function changedFields({ current, changes }: ChangedFieldsParams): FieldValues {
  const next: Record<string, CardFieldValue> = {};
  for (const [name, value] of Object.entries(current)) {
    if (!Object.hasOwn(changes, name)) {
      next[name] = value;
    }
  }
  for (const [name, value] of Object.entries(changes)) {
    if (value !== null) {
      next[name] = value;
    }
  }
  return next;
}

interface CardChangeParams<T> {
  readonly card: BoardCard;
  readonly intent: T;
}

function editedCard({
  card,
  intent,
}: CardChangeParams<EditCardIntent>): BoardCard {
  return {
    ...card,
    title: intent.title ?? card.title,
    description:
      intent.description === undefined
        ? card.description
        : (intent.description ?? undefined),
    fields: intent.fields
      ? changedFields({ current: card.fields ?? {}, changes: intent.fields })
      : card.fields,
  };
}

function withLabelToggled({
  card,
  intent,
}: CardChangeParams<CardLabelIntent>): BoardCard {
  const others = (card.labelIds ?? []).filter((id) => id !== intent.labelId);
  return {
    ...card,
    labelIds: intent.on ? [...others, intent.labelId] : others,
  };
}

function withItemChecked({
  card,
  intent,
}: CardChangeParams<CheckItemIntent>): BoardCard {
  const checklist = (card.checklist ?? []).map((item) =>
    item.id === intent.itemId ? { ...item, done: intent.done } : item,
  );
  return { ...card, checklist };
}

function withTypeChosen({
  card,
  intent,
}: CardChangeParams<SetCardTypeIntent>): BoardCard {
  if (intent.typeId === null) {
    return { ...card, typeId: undefined, fields: {} };
  }
  return {
    ...card,
    typeId: intent.typeId,
    fields: changedFields({ current: {}, changes: intent.fields ?? {} }),
  };
}

export type BoardIntentParams = IntentOnBoardParams<BoardIntent>;

/** O quadro com o efeito provável da intenção sobre um card; a intenção que não é de card deixa o quadro como está. */
export function previewCardIntent({ board, intent }: BoardIntentParams): Board {
  switch (intent.kind) {
    case 'move-card':
      return previewMove({ board, intent });
    case 'edit-card':
      return previewCard({
        board,
        cardId: intent.cardId,
        change: (card) => editedCard({ card, intent }),
      });
    case 'card-label':
      return previewCard({
        board,
        cardId: intent.cardId,
        change: (card) => withLabelToggled({ card, intent }),
      });
    case 'due':
      return previewCard({
        board,
        cardId: intent.cardId,
        change: (card) => ({
          ...card,
          dueDate: intent.date ?? undefined,
          dueDone: intent.date === null ? false : card.dueDone,
        }),
      });
    case 'due-done':
      return previewCard({
        board,
        cardId: intent.cardId,
        change: (card) => ({ ...card, dueDone: intent.done }),
      });
    case 'assignee':
      return previewCard({
        board,
        cardId: intent.cardId,
        change: (card) => ({
          ...card,
          assigneeId: intent.personId ?? undefined,
        }),
      });
    case 'check-item':
      return previewCard({
        board,
        cardId: intent.cardId,
        change: (card) => withItemChecked({ card, intent }),
      });
    case 'set-card-type':
      return previewCard({
        board,
        cardId: intent.cardId,
        change: (card) => withTypeChosen({ card, intent }),
      });
    default:
      return board;
  }
}
