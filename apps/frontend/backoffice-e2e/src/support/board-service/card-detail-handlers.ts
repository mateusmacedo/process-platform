import { cardOf, commitCard } from './card-handlers';
import {
  type BoardAnswer,
  type BoardHandler,
  type BoardRequest,
  bodyOf,
  cardInWorkspace,
  type HandlerTable,
  refuseInput,
} from './handler';
import type { CardRecord } from './records';

function chooseType(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const body = bodyOf(request);
  const typeId = body.requiredText('typeId');
  const known = request.world
    .boardOf(card)
    .cardTypes.some((type) => type.id === typeId);
  if (!known) {
    refuseInput(`Tipo desconhecido: ${typeId}.`);
  }
  const typed: CardRecord = {
    ...card,
    typeId,
    fields: { ...body.object('fields') },
  };
  request.world.recordActivity({
    card: typed,
    type: 'card.type-changed.v1',
    body: { typeId },
  });
  return commitCard({ request, card: typed });
}

function clearType(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const untyped: CardRecord = { ...card, typeId: null, fields: {} };
  request.world.recordActivity({ card, type: 'card.type-cleared.v1' });
  return commitCard({ request, card: untyped });
}

function assign(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const personId = bodyOf(request).requiredText('personId');
  request.world.recordActivity({
    card,
    type: 'card.assigned.v1',
    body: { personId },
  });
  return commitCard({ request, card: { ...card, assigneeId: personId } });
}

function unassign(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  request.world.recordActivity({ card, type: 'card.unassigned.v1' });
  return commitCard({ request, card: { ...card, assigneeId: null } });
}

function setParent(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const parentId = bodyOf(request).requiredText('parentId');
  cardInWorkspace({ request, cardId: parentId });
  request.world.recordActivity({
    card,
    type: 'card.parent-changed.v1',
    body: { parentId },
  });
  return commitCard({ request, card: { ...card, parentId } });
}

function clearParent(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  request.world.recordActivity({ card, type: 'card.parent-changed.v1' });
  return commitCard({ request, card: { ...card, parentId: null } });
}

interface CardInRequest {
  readonly request: BoardRequest;
  readonly card: CardRecord;
}

/** O nome da etiqueta do caminho (`{labelId}`), que precisa existir no quadro do card. */
function labelName({ request, card }: CardInRequest): string {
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
  const name = labelName({ request, card });
  const { labelId } = request.params;
  const labelIds = card.labelIds.includes(labelId)
    ? card.labelIds
    : [...card.labelIds, labelId];
  request.world.recordActivity({
    card,
    type: 'card.labels-changed.v1',
    body: { added: [name] },
  });
  return commitCard({ request, card: { ...card, labelIds } });
}

function removeLabel(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const name = labelName({ request, card });
  const labelIds = card.labelIds.filter((id) => id !== request.params.labelId);
  request.world.recordActivity({
    card,
    type: 'card.labels-changed.v1',
    body: { removed: [name] },
  });
  return commitCard({ request, card: { ...card, labelIds } });
}

function setDue(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const date = bodyOf(request).requiredText('date');
  request.world.recordActivity({
    card,
    type: 'card.due-changed.v1',
    body: { due: date },
  });
  return commitCard({
    request,
    card: { ...card, dueDate: date, dueDone: false },
  });
}

interface DueCommand {
  /** O card com o prazo mudado. */
  readonly change: (card: CardRecord) => CardRecord;
  /** O tipo do evento no histórico. */
  readonly type: string;
}

function dueCommand({ change, type }: DueCommand): BoardHandler {
  return (request) => {
    const card = cardOf(request);
    request.world.recordActivity({ card, type });
    return commitCard({ request, card: change(card) });
  };
}

interface LegacyField {
  readonly field: 'legacyProcess' | 'legacyStepOf';
  /** Limpa o campo; sem ele, grava o corpo do pedido. */
  readonly clear: boolean;
}

function legacyField({ field, clear }: LegacyField): BoardHandler {
  return (request) => {
    const card = cardOf(request);
    const value = clear ? null : bodyOf(request).json;
    return commitCard({ request, card: { ...card, [field]: value } });
  };
}

/** Os handlers do que o card carrega: tipo, responsável, pai, etiquetas, prazo e transição. */
export const CARD_DETAIL_HANDLERS: HandlerTable = {
  'put /cards/{cardId}/type': chooseType,
  'delete /cards/{cardId}/type': clearType,
  'put /cards/{cardId}/assignee': assign,
  'delete /cards/{cardId}/assignee': unassign,
  'put /cards/{cardId}/parent': setParent,
  'delete /cards/{cardId}/parent': clearParent,
  'put /cards/{cardId}/labels/{labelId}': addLabel,
  'delete /cards/{cardId}/labels/{labelId}': removeLabel,
  'put /cards/{cardId}/due': setDue,
  'delete /cards/{cardId}/due': dueCommand({
    change: (card) => ({ ...card, dueDate: null, dueDone: false }),
    type: 'card.due-cleared.v1',
  }),
  'post /cards/{cardId}/due/complete': dueCommand({
    change: (card) => ({ ...card, dueDone: true }),
    type: 'card.due-completed.v1',
  }),
  'post /cards/{cardId}/due/reopen': dueCommand({
    change: (card) => ({ ...card, dueDone: false }),
    type: 'card.due-reopened.v1',
  }),
  'put /cards/{cardId}/legacy-process': legacyField({
    field: 'legacyProcess',
    clear: false,
  }),
  'delete /cards/{cardId}/legacy-process': legacyField({
    field: 'legacyProcess',
    clear: true,
  }),
  'put /cards/{cardId}/legacy-step-of': legacyField({
    field: 'legacyStepOf',
    clear: false,
  }),
  'delete /cards/{cardId}/legacy-step-of': legacyField({
    field: 'legacyStepOf',
    clear: true,
  }),
};
