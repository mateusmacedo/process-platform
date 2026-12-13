import { cardOf, commitCard } from './card-handlers';
import {
  type BoardAnswer,
  type BoardRequest,
  type HandlerTable,
  newId,
} from './handler';
import type { ArchivedRecord, CardRecord } from './records';
import { cardView } from './views';
import type { ActivityEntry } from './world';

const CREATED = 201;
const COPY_MARK = ' (cópia)';

interface TreeChange {
  readonly request: BoardRequest;
  /** O card do comando, que entra na resposta. */
  readonly card: CardRecord;
  /** A versão nova de um card da árvore, ou `null` para o que fica como está. */
  readonly change: (member: CardRecord) => CardRecord | null;
  /** O evento que cada card mudado ganha no histórico. */
  readonly activity: (changed: CardRecord) => ActivityEntry;
}

/**
 * Muda o card e os descendentes de uma vez, como o arquivo e a restauração do `board`: cada card mudado ganha o
 * evento no histórico e os descendentes, a revisão seguinte; a do card do comando sobe com a resposta.
 */
function commitTree({
  request,
  card,
  change,
  activity,
}: TreeChange): BoardAnswer {
  const { world } = request;
  let root = card;
  for (const member of world.treeOf(card)) {
    const changed = change(member);
    if (changed === null) {
      continue;
    }
    world.recordActivity({ card: changed, ...activity(changed) });
    if (member.id === card.id) {
      root = changed;
    } else {
      world.saveCard({ ...changed, revision: changed.revision + 1 });
    }
  }
  return commitCard({ request, card: root });
}

function archiveCard(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const archived: ArchivedRecord = {
    at: new Date().toISOString(),
    rootId: card.id,
  };
  return commitTree({
    request,
    card,
    change: (member) =>
      member.archived === null ? { ...member, archived } : null,
    activity: () => ({ type: 'card.archived.v1' }),
  });
}

function restoreCard(request: BoardRequest): BoardAnswer {
  const card = cardOf(request);
  const rootId = card.archived?.rootId ?? card.id;
  return commitTree({
    request,
    card,
    change: (member) =>
      member.archived?.rootId === rootId ? { ...member, archived: null } : null,
    activity: (changed) => ({
      type: 'card.restored.v1',
      body: { columnId: changed.columnId },
    }),
  });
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
  const { world } = request;
  const board = world.boardOf(original);
  const copy = world.addCard({
    ...original,
    id: newId('card'),
    number: world.reserveCardNumber(board.id),
    title: root ? `${original.title}${COPY_MARK}` : original.title,
    parentId,
    blockedBy: [],
    relatedCardIds: [],
    archived: null,
    capacityWait: null,
    revision: 1,
    position: original.position + 0.5,
  });
  world.recordActivity({
    card: copy,
    type: 'card.copied.v1',
    body: {
      fromCode: `${board.codePrefix}-${original.number}`,
      from: { title: original.title },
    },
  });
  for (const child of world.childrenOf(original.id)) {
    if (child.archived === null && child.id !== copy.id) {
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
    body: cardView({ world: request.world, card: copy }),
    revision: copy.revision,
  };
}

/** Os handlers que valem para o card e os descendentes: arquivo, restauração e cópia. */
export const CARD_TREE_HANDLERS: HandlerTable = {
  'post /cards/{cardId}/archive': archiveCard,
  'post /cards/{cardId}/restore': restoreCard,
  'post /cards/{cardId}/copies': copyCard,
};
