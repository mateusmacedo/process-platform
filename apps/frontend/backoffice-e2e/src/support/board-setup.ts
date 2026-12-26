import { MAIN_BOARD_ID } from './board-service/baseline';
import { addBindingVersion } from './board-service/bindings';
import type {
  AutomatedMoveAtCapacity,
  BindingRecord,
  BindingTriggerRecord,
  CardRecord,
  EventStartRecord,
  ManualColumnChanges,
  MilestoneRecord,
  OccurrencesRecord,
} from './board-service/records';
import type { BoardSeed, CardSeed, ColumnSeed } from './board-service/seeds';
import type { BoardWorld } from './board-service/world';

/** As barreiras da política do movimento do quadro, como o `board` as nomeia em `rules`. As reações são automações. */
export type BoardRule =
  | 'parentWaitsChildren'
  | 'doneWaitsProcess'
  | 'doneWaitsBlockers';

export interface WithDoneLaneParams {
  readonly seed: BoardSeed;
  readonly laneId: string;
  /** As regras ligadas; as outras ficam desligadas. */
  readonly rules?: readonly BoardRule[];
}

/** O mesmo quadro com a coluna de conclusão escolhida e as regras pedidas ligadas. */
export function withDoneLane({
  seed,
  laneId,
  rules = [],
}: WithDoneLaneParams): BoardSeed {
  return { ...seed, doneColumnId: laneId, rules };
}

function cardSeedOf(entry: string | CardSeed): CardSeed {
  return typeof entry === 'string' ? { title: entry } : entry;
}

export interface WithCardFieldsParams {
  readonly seed: BoardSeed;
  readonly cardId: string;
  /** Os campos que entram no card, por cima dos que ele já tem (`parentId`, `blockedBy`...). */
  readonly fields: Partial<CardSeed>;
}

/** O mesmo quadro com campos a mais num card, como a relação com o pai ou os bloqueadores. */
export function withCardFields({
  seed,
  cardId,
  fields,
}: WithCardFieldsParams): BoardSeed {
  const columns: ColumnSeed[] = [];
  for (const column of seed.columns) {
    const cards: CardSeed[] = [];
    for (const entry of column.cards ?? []) {
      const item = cardSeedOf(entry);
      cards.push(item.id === cardId ? { ...item, ...fields } : item);
    }
    columns.push({ ...column, cards });
  }
  return { ...seed, columns };
}

export interface MoveCardParams {
  readonly seed: BoardSeed;
  readonly cardId: string;
  readonly laneId: string;
}

/** O mesmo quadro com o card no fim de outra coluna. */
export function withCardMoved({
  seed,
  cardId,
  laneId,
}: MoveCardParams): BoardSeed {
  let moved: CardSeed | undefined;
  const columns: ColumnSeed[] = [];
  for (const column of seed.columns) {
    const kept: CardSeed[] = [];
    for (const entry of column.cards ?? []) {
      const item = cardSeedOf(entry);
      if (item.id === cardId) {
        moved = item;
      } else {
        kept.push(item);
      }
    }
    columns.push({ ...column, cards: kept });
  }
  if (moved === undefined) {
    throw new Error(`O quadro semeado não tem o card ${cardId}.`);
  }
  const target = columns.find((column) => column.id === laneId);
  if (target === undefined) {
    throw new Error(`O quadro semeado não tem a coluna ${laneId}.`);
  }
  const placed = moved;
  return {
    ...seed,
    columns: columns.map((column) =>
      column === target
        ? { ...column, cards: [...(column.cards ?? []), placed] }
        : column,
    ),
  };
}

export interface SavedCardParams {
  readonly board: BoardWorld;
  readonly cardId: string;
}

/** O card como o `board` simulado guardou, em qualquer quadro; `undefined` sem ele. */
export function savedCard({
  board,
  cardId,
}: SavedCardParams): CardRecord | undefined {
  return board.cards.find((card) => card.id === cardId);
}

export interface BindingSeed {
  /** A coluna de início do vínculo. */
  readonly triggerColumnId: string;
  readonly processId: string;
  /** Sem ela, a versão 1. */
  readonly processVersion?: number;
  /** Sem ela, a chave do processo, como o painel cria a de um vínculo novo. */
  readonly bindingKey?: string;
  /** Sem ele, o quadro principal. */
  readonly boardId?: string;
  readonly milestones?: readonly MilestoneRecord[];
  readonly guardedColumnIds?: readonly string[];
  readonly manualColumnChangesDuringRun?: ManualColumnChanges;
  /** Sem ela, `exceed`, como o vínculo gravado antes da opção existir. */
  readonly onAutomatedMoveAtCapacity?: AutomatedMoveAtCapacity;
  /** Os Inícios que o vínculo espera: com eles, é por evento, e a coluna de início é a em que o card nasce. */
  readonly starts?: readonly EventStartRecord[];
  readonly occurrences?: OccurrencesRecord;
}

/** O gatilho por coluna, para qualquer tipo de card, ou, com os Inícios, o por evento. */
function seededTrigger({
  triggerColumnId,
  starts,
}: BindingSeed): BindingTriggerRecord {
  if (starts === undefined) {
    return {
      kind: 'column',
      columnId: triggerColumnId,
      cardTypeMatch: 'any',
      cardTypeId: null,
    };
  }
  return {
    kind: 'event',
    columnId: triggerColumnId,
    cardTypeMatch: 'default',
    cardTypeId: null,
    starts,
  };
}

export interface SeedBindingParams {
  readonly board: BoardWorld;
  readonly binding: BindingSeed;
}

/** Ativa um vínculo no quadro, na versão 1, como se alguém o tivesse ativado em "Configurar quadro". */
export function seedBinding({
  board,
  binding,
}: SeedBindingParams): BindingRecord {
  const boardRecord = board.board({
    workspaceId: board.workspaceId,
    boardId: binding.boardId ?? MAIN_BOARD_ID,
  });
  const record: BindingRecord = {
    bindingKey: binding.bindingKey ?? binding.processId,
    version: 1,
    trigger: seededTrigger(binding),
    processId: binding.processId,
    processVersion: binding.processVersion ?? 1,
    milestones: [...(binding.milestones ?? [])],
    guardedColumnIds: [...(binding.guardedColumnIds ?? [])],
    manualColumnChangesDuringRun:
      binding.manualColumnChangesDuringRun ?? 'allowed',
    onAutomatedMoveAtCapacity: binding.onAutomatedMoveAtCapacity ?? 'exceed',
    activatedBy: board.actor,
    activatedAt: new Date().toISOString(),
    active: true,
    occurrences: binding.occurrences,
  };
  addBindingVersion({ world: board, board: boardRecord, binding: record });
  return record;
}
