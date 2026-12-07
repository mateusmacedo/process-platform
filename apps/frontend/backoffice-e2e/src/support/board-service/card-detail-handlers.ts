import { cardAnswer, cardOf } from './card-handlers';
import {
  type BoardAnswer,
  type BoardHandler,
  type BoardRequest,
  bodyOf,
  type HandlerTable,
  newId,
  refuseInput,
  requiredText,
  workspaceOf,
} from './handler';
import type { CardRecord, JsonObject } from './records';
import { cardView } from './views';

const CREATED = 201;
const COPY_MARK = ' (cópia)';

function archiveCard(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const archived = { at: new Date().toISOString(), rootId: card.id };
  for (const member of request.world.treeOf(card)) {
    if (member.archived === null) {
      member.archived = { ...archived };
      request.world.recordActivity({ card: member, type: 'card.archived.v1' });
      if (member !== card) {
        member.revision += 1;
      }
    }
  }
  return cardAnswer(request, card);
}

function restoreCard(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const rootId = card.archived?.rootId ?? card.id;
  for (const member of request.world.treeOf(card)) {
    if (member.archived?.rootId === rootId) {
      member.archived = null;
      request.world.recordActivity({
        card: member,
        type: 'card.restored.v1',
        body: { columnId: member.columnId },
      });
      if (member !== card) {
        member.revision += 1;
      }
    }
  }
  return cardAnswer(request, card);
}

interface CopyParams {
  readonly request: BoardRequest;
  readonly original: CardRecord;
  readonly parentId: string | null;
  /** A cópia do card escolhido, a única com a marca de cópia no título. */
  readonly root: boolean;
}

/** Copia o card e os descendentes vivos, como o `board`: bloqueadores, relações e anexos ficam no original. */
function copyTree({
  request,
  original,
  parentId,
  root,
}: CopyParams): CardRecord {
  const board = request.world.boardOf(original);
  const number = board.nextNumber;
  board.nextNumber += 1;
  const copy: CardRecord = {
    ...structuredClone(original),
    id: newId('card'),
    number,
    title: root ? `${original.title}${COPY_MARK}` : original.title,
    parentId,
    blockedBy: [],
    relatedCardIds: [],
    archived: null,
    revision: 1,
    position: original.position + 0.5,
  };
  request.world.cards.push(copy);
  request.world.recordActivity({
    card: copy,
    type: 'card.copied.v1',
    body: {
      fromCode: `${board.codePrefix}-${original.number}`,
      from: { title: original.title },
    },
  });
  for (const child of request.world.childrenOf(original.id)) {
    if (child.archived === null && child !== copy) {
      copyTree({ request, original: child, parentId: copy.id, root: false });
    }
  }
  return copy;
}

function copyCard(request: BoardRequest): BoardAnswer {
  const original = cardOf(request);
  const copy = copyTree({
    request,
    original,
    parentId: original.parentId,
    root: true,
  });
  return {
    status: CREATED,
    body: cardView(request.world, copy),
    revision: copy.revision,
  };
}

function chooseType(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const body = bodyOf(request);
  const typeId = requiredText(body, 'typeId');
  const known = request.world
    .boardOf(card)
    .cardTypes.some((type) => type.id === typeId);
  if (!known) {
    refuseInput(`Tipo desconhecido: ${typeId}.`);
  }
  card.typeId = typeId;
  card.fields =
    typeof body.fields === 'object' && body.fields !== null
      ? { ...(body.fields as JsonObject) }
      : {};
  request.world.recordActivity({
    card,
    type: 'card.type-changed.v1',
    body: { typeId },
  });
  return cardAnswer(request, card);
}

function clearType(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  card.typeId = null;
  card.fields = {};
  request.world.recordActivity({ card, type: 'card.type-cleared.v1' });
  return cardAnswer(request, card);
}

function assign(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const personId = requiredText(bodyOf(request), 'personId');
  card.assigneeId = personId;
  request.world.recordActivity({
    card,
    type: 'card.assigned.v1',
    body: { personId },
  });
  return cardAnswer(request, card);
}

function unassign(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  card.assigneeId = null;
  request.world.recordActivity({ card, type: 'card.unassigned.v1' });
  return cardAnswer(request, card);
}

function setParent(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const parentId = requiredText(bodyOf(request), 'parentId');
  request.world.card(workspaceOf(request), parentId);
  card.parentId = parentId;
  request.world.recordActivity({
    card,
    type: 'card.parent-changed.v1',
    body: { parentId },
  });
  return cardAnswer(request, card);
}

function clearParent(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  card.parentId = null;
  request.world.recordActivity({ card, type: 'card.parent-changed.v1' });
  return cardAnswer(request, card);
}

function labelName(request: BoardRequest, card: CardRecord): string {
  const { labelId } = request.params;
  const label = request.world
    .boardOf(card)
    .labels.find((item) => item.id === labelId);
  if (label === undefined) {
    refuseInput(`Etiqueta desconhecida: ${labelId}.`);
  }
  return label.name;
}

function addLabel(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const name = labelName(request, card);
  if (!card.labelIds.includes(request.params.labelId)) {
    card.labelIds.push(request.params.labelId);
  }
  request.world.recordActivity({
    card,
    type: 'card.labels-changed.v1',
    body: { added: [name] },
  });
  return cardAnswer(request, card);
}

function removeLabel(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const name = labelName(request, card);
  card.labelIds = card.labelIds.filter((id) => id !== request.params.labelId);
  request.world.recordActivity({
    card,
    type: 'card.labels-changed.v1',
    body: { removed: [name] },
  });
  return cardAnswer(request, card);
}

function setDue(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const date = requiredText(bodyOf(request), 'date');
  card.dueDate = date;
  card.dueDone = false;
  request.world.recordActivity({
    card,
    type: 'card.due-changed.v1',
    body: { due: date },
  });
  return cardAnswer(request, card);
}

function dueCommand(
  change: (card: CardRecord) => void,
  type: string,
): BoardHandler {
  return (request) => {
    const card = cardOf(request);
    change(card);
    request.world.recordActivity({ card, type });
    return cardAnswer(request, card);
  };
}

function legacyField(
  field: 'legacyProcess' | 'legacyStepOf',
  clear: boolean,
): BoardHandler {
  return (request) => {
    const card = cardOf(request);
    card[field] = clear ? null : bodyOf(request);
    return cardAnswer(request, card);
  };
}

/** Os handlers do que o card carrega: arquivo, cópia, tipo, responsável, pai, etiquetas, prazo e transição. */
export const CARD_DETAIL_HANDLERS: HandlerTable = {
  'post /cards/{cardId}/archive': archiveCard,
  'post /cards/{cardId}/restore': restoreCard,
  'post /cards/{cardId}/copies': copyCard,
  'put /cards/{cardId}/type': chooseType,
  'delete /cards/{cardId}/type': clearType,
  'put /cards/{cardId}/assignee': assign,
  'delete /cards/{cardId}/assignee': unassign,
  'put /cards/{cardId}/parent': setParent,
  'delete /cards/{cardId}/parent': clearParent,
  'put /cards/{cardId}/labels/{labelId}': addLabel,
  'delete /cards/{cardId}/labels/{labelId}': removeLabel,
  'put /cards/{cardId}/due': setDue,
  'delete /cards/{cardId}/due': dueCommand((card) => {
    card.dueDate = null;
    card.dueDone = false;
  }, 'card.due-cleared.v1'),
  'post /cards/{cardId}/due/complete': dueCommand((card) => {
    card.dueDone = true;
  }, 'card.due-completed.v1'),
  'post /cards/{cardId}/due/reopen': dueCommand((card) => {
    card.dueDone = false;
  }, 'card.due-reopened.v1'),
  'put /cards/{cardId}/legacy-process': legacyField('legacyProcess', false),
  'delete /cards/{cardId}/legacy-process': legacyField('legacyProcess', true),
  'put /cards/{cardId}/legacy-step-of': legacyField('legacyStepOf', false),
  'delete /cards/{cardId}/legacy-step-of': legacyField('legacyStepOf', true),
};
