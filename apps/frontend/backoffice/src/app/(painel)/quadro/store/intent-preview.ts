import {
  type Board,
  type BoardCard,
  type BoardLane,
  type CardFieldValue,
  findCard,
} from '../model/board';
import type { BoardIntent, FieldChanges } from './board-intents';
import { withColumnAt } from './service-board';
import { withCardPlaced } from './service-cards';

function laneUpdate(
  board: Board,
  columnId: string,
  update: Partial<BoardLane>,
): Board {
  return {
    ...board,
    lanes: board.lanes.map((lane) =>
      lane.id === columnId ? { ...lane, ...update } : lane,
    ),
  };
}

function previewMove(
  board: Board,
  intent: Extract<BoardIntent, { kind: 'move-card' }>,
): Board {
  const found = findCard({ lanes: board.lanes, cardId: intent.cardId });
  if (!found) {
    return board;
  }
  return withCardPlaced(board, {
    card: found.card,
    laneId: intent.columnId,
    placement:
      intent.beforeCardId === undefined
        ? { kind: 'end' }
        : { kind: 'before', cardId: intent.beforeCardId },
  });
}

/** O quadro com o card mudado no lugar dele; o card que não está na tela fica como está. */
function previewCard(
  board: Board,
  cardId: string,
  change: (card: BoardCard) => BoardCard,
): Board {
  const found = findCard({ lanes: board.lanes, cardId });
  if (!found) {
    return board;
  }
  return withCardPlaced(board, {
    card: change(found.card),
    laneId: found.lane.id,
    placement: { kind: 'keep' },
  });
}

/** Os valores dos campos com as mudanças pedidas; `null` tira o valor. */
function changedFields(
  current: Readonly<Record<string, CardFieldValue>>,
  changes: FieldChanges,
): Readonly<Record<string, CardFieldValue>> {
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

function editedCard(
  card: BoardCard,
  intent: Extract<BoardIntent, { kind: 'edit-card' }>,
): BoardCard {
  return {
    ...card,
    title: intent.title ?? card.title,
    description:
      intent.description === undefined
        ? card.description
        : (intent.description ?? undefined),
    fields: intent.fields
      ? changedFields(card.fields ?? {}, intent.fields)
      : card.fields,
  };
}

function withLabelToggled(
  card: BoardCard,
  intent: Extract<BoardIntent, { kind: 'card-label' }>,
): BoardCard {
  const others = (card.labelIds ?? []).filter((id) => id !== intent.labelId);
  return {
    ...card,
    labelIds: intent.on ? [...others, intent.labelId] : others,
  };
}

function withItemChecked(
  card: BoardCard,
  intent: Extract<BoardIntent, { kind: 'check-item' }>,
): BoardCard {
  const checklist = (card.checklist ?? []).map((item) =>
    item.id === intent.itemId ? { ...item, done: intent.done } : item,
  );
  return { ...card, checklist };
}

function withTypeChosen(
  card: BoardCard,
  intent: Extract<BoardIntent, { kind: 'set-card-type' }>,
): BoardCard {
  if (intent.typeId === null) {
    return { ...card, typeId: undefined, fields: {} };
  }
  return {
    ...card,
    typeId: intent.typeId,
    fields: changedFields({}, intent.fields ?? {}),
  };
}

function previewCardIntent(board: Board, intent: BoardIntent): Board {
  switch (intent.kind) {
    case 'move-card':
      return previewMove(board, intent);
    case 'edit-card':
      return previewCard(board, intent.cardId, (card) =>
        editedCard(card, intent),
      );
    case 'card-label':
      return previewCard(board, intent.cardId, (card) =>
        withLabelToggled(card, intent),
      );
    case 'due':
      return previewCard(board, intent.cardId, (card) => ({
        ...card,
        dueDate: intent.date ?? undefined,
        dueDone: intent.date === null ? false : card.dueDone,
      }));
    case 'due-done':
      return previewCard(board, intent.cardId, (card) => ({
        ...card,
        dueDone: intent.done,
      }));
    case 'assignee':
      return previewCard(board, intent.cardId, (card) => ({
        ...card,
        assigneeId: intent.personId ?? undefined,
      }));
    case 'check-item':
      return previewCard(board, intent.cardId, (card) =>
        withItemChecked(card, intent),
      );
    case 'set-card-type':
      return previewCard(board, intent.cardId, (card) =>
        withTypeChosen(card, intent),
      );
    default:
      return board;
  }
}

function previewCatalogIntent(board: Board, intent: BoardIntent): Board {
  switch (intent.kind) {
    case 'edit-label':
      return {
        ...board,
        labels: board.labels.map((label) =>
          label.id === intent.labelId
            ? {
                ...label,
                name: intent.name ?? label.name,
                color: intent.color ?? label.color,
              }
            : label,
        ),
      };
    case 'edit-card-type':
      return {
        ...board,
        config: {
          ...board.config,
          cardTypes: board.config.cardTypes?.map((type) =>
            type.id === intent.typeId
              ? {
                  ...type,
                  name: intent.name ?? type.name,
                  color: intent.color ?? type.color,
                }
              : type,
          ),
        },
      };
    default:
      return previewCardIntent(board, intent);
  }
}

/**
 * O quadro como a tela o mostra enquanto a intenção não volta do serviço: mover, reordenar, editar o texto, os campos,
 * as etiquetas, o prazo, o responsável, o checklist e o tipo do card, e as políticas e os nomes da coluna, do quadro e
 * dos catálogos. Criar, remover, arquivar, copiar e as relações esperam a resposta, porque é o serviço quem dá o id e
 * quem confere se pode.
 */
export function previewIntent(board: Board, intent: BoardIntent): Board {
  switch (intent.kind) {
    case 'move-column':
      return withColumnAt(board, intent.columnId, intent.index);
    case 'rename-column':
      return laneUpdate(board, intent.columnId, { title: intent.name });
    case 'show-column':
      return laneUpdate(board, intent.columnId, { hidden: intent.hidden });
    case 'lock-column':
      return laneUpdate(board, intent.columnId, { locked: intent.locked });
    case 'wip-limit':
      return laneUpdate(board, intent.columnId, {
        wipLimit: intent.limit ?? undefined,
        wipStrict: intent.limit === null ? undefined : intent.strict,
      });
    case 'done-column':
      return {
        ...board,
        config: { ...board.config, doneLaneId: intent.columnId ?? undefined },
      };
    case 'rule':
      return {
        ...board,
        config: {
          ...board.config,
          rules: { ...board.config.rules, [intent.rule]: intent.enabled },
        },
      };
    case 'code-prefix':
      return {
        ...board,
        config: { ...board.config, keyPrefix: intent.codePrefix },
      };
    default:
      return previewCatalogIntent(board, intent);
  }
}
