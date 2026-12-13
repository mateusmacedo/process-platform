import type { RefusalReason } from '../service-refusal';
import { newId, refuseConflict } from './handler';
import type { BoardRecord, CardRecord, ColumnRecord } from './records';
import { requireColumnEntry, requireProcessAtDone } from './run-guards';
import type { BoardWorld } from './world';

const POSITION_GAP = 1;
const COLUMN_LOCKED: RefusalReason = {
  code: 'column_locked',
  message: 'A coluna está travada.',
};

interface Arrival {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly column: ColumnRecord;
  /** O card que chega; fora dele, a coluna conta só os que já estão lá. */
  readonly card?: CardRecord;
}

/** Recusa a entrada na coluna travada ou no limite rígido cheio, como o `board` faz no movimento e na criação. */
export function admit({ world, board, column, card }: Arrival): void {
  if (column.locked) {
    refuseConflict(COLUMN_LOCKED);
  }
  const others = world
    .columnCards({ board, columnId: column.id })
    .filter((candidate) => candidate.id !== card?.id);
  if (column.wip?.strict === true && others.length >= column.wip.limit) {
    refuseConflict({
      code: 'column_wip_limit',
      message: 'A coluna chegou ao limite.',
    });
  }
}

interface Barrier {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly card: CardRecord;
}

interface DoneCheck {
  readonly board: BoardRecord;
  readonly card: CardRecord;
}

function isDone({ board, card }: DoneCheck): boolean {
  return board.doneColumnId !== null && card.columnId === board.doneColumnId;
}

function hasPendingBlocker({ world, board, card }: Barrier): boolean {
  for (const blockerId of card.blockedBy) {
    const blocker = world.cards.find((candidate) => candidate.id === blockerId);
    const pending =
      blocker !== undefined &&
      blocker.archived === null &&
      !isDone({ board, card: blocker });
    if (pending) {
      return true;
    }
  }
  return false;
}

function hasPendingChild({ world, board, card }: Barrier): boolean {
  for (const child of world.childrenOf(card.id)) {
    if (child.archived === null && !isDone({ board, card: child })) {
      return true;
    }
  }
  return false;
}

/** As barreiras da coluna de conclusão: `doneWaitsBlockers` e `parentWaitsChildren` (`409 card_blocked`). */
function holdAtDone(barrier: Barrier): void {
  const { rules } = barrier.board;
  if (rules.includes('doneWaitsBlockers') && hasPendingBlocker(barrier)) {
    refuseConflict({
      code: 'card_blocked',
      message: 'O card espera as dependências.',
    });
  }
  if (rules.includes('parentWaitsChildren') && hasPendingChild(barrier)) {
    refuseConflict({
      code: 'card_blocked',
      message: 'O card espera os filhos.',
    });
  }
}

interface Move {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  /** A coluna de destino. */
  readonly column: ColumnRecord;
  readonly card: CardRecord;
}

/**
 * As recusas do movimento para outra coluna: a guarda das colunas do processo, a de origem travada, a entrada no
 * destino e as barreiras da coluna de conclusão.
 */
export function admitMove({ world, board, column, card }: Move): void {
  if (column.id === card.columnId) {
    return;
  }
  requireColumnEntry({ world, board, card, column });
  const origin = world.column({ board, columnId: card.columnId });
  if (origin.locked) {
    refuseConflict(COLUMN_LOCKED);
  }
  admit({ world, board, column, card });
  if (column.id === board.doneColumnId) {
    requireProcessAtDone({ world, board, card, column });
    holdAtDone({ world, board, card });
  }
}

interface Placement {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly columnId: string;
  readonly beforeCardId?: string;
  /** O card que muda de lugar, fora da conta da coluna. */
  readonly card?: CardRecord;
}

/** A posição no fim da coluna, ou logo antes de `beforeCardId`. */
export function positionIn({
  world,
  board,
  columnId,
  beforeCardId,
  card,
}: Placement): number {
  const cards = world
    .columnCards({ board, columnId })
    .filter((candidate) => candidate.id !== card?.id);
  const beforeIndex = cards.findIndex(
    (candidate) => candidate.id === beforeCardId,
  );
  if (beforeIndex < 0) {
    const last = cards.at(-1);
    return last === undefined ? POSITION_GAP : last.position + POSITION_GAP;
  }
  const before = cards[beforeIndex];
  const previous = cards[beforeIndex - 1];
  const floor =
    previous === undefined ? before.position - POSITION_GAP : previous.position;
  return (floor + before.position) / 2;
}

interface NewCard {
  readonly world: BoardWorld;
  readonly board: BoardRecord;
  readonly columnId: string;
  readonly title: string;
  readonly description?: string;
  readonly parent?: CardRecord;
}

/** Cria o card no fim da coluna, com o número seguinte do quadro e, com `childInherits`, as etiquetas do pai. */
export function placeNewCard({
  world,
  board,
  columnId,
  title,
  description = '',
  parent,
}: NewCard): CardRecord {
  const inherits =
    parent !== undefined && board.rules.includes('childInherits');
  const card = world.addCard({
    id: newId('card'),
    boardId: board.id,
    columnId,
    number: world.reserveCardNumber(board.id),
    title,
    description,
    typeId: null,
    fields: {},
    labelIds: inherits ? [...parent.labelIds] : [],
    dueDate: null,
    dueDone: false,
    checklist: [],
    assigneeId: null,
    parentId: parent?.id ?? null,
    blockedBy: [],
    relatedCardIds: [],
    archived: null,
    run: null,
    delegatedTaskId: null,
    capacityWait: null,
    revision: 1,
    position: positionIn({ world, board, columnId }),
  });
  world.recordActivity({
    card,
    type: 'card.created.v1',
    body: { columnId, title },
  });
  return card;
}
