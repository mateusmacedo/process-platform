import type {
  CardRecord,
  CardTypeRecord,
  ChecklistItemRecord,
  ColumnRecord,
  JsonObject,
  LabelRecord,
  WipRecord,
} from './records';

/** O card da semente: só o título é obrigatório; o `id` padrão é `card-<número>`. */
export interface CardSeed {
  readonly title: string;
  readonly id?: string;
  readonly description?: string;
  readonly labelIds?: readonly string[];
  readonly checklist?: readonly ChecklistItemRecord[];
  readonly parentId?: string;
  readonly blockedBy?: readonly string[];
  readonly relatedCardIds?: readonly string[];
  readonly typeId?: string;
  readonly fields?: JsonObject;
  readonly assigneeId?: string;
  readonly dueDate?: string;
  readonly legacyProcess?: JsonObject;
}

export interface ColumnSeed {
  readonly id: string;
  readonly name: string;
  /** Os cards na ordem da coluna; o texto vira um card só com título. */
  readonly cards?: readonly (string | CardSeed)[];
  readonly wip?: WipRecord;
  readonly hidden?: boolean;
  readonly locked?: boolean;
}

export interface CardTypeSeed {
  readonly id: string;
  readonly name: string;
  readonly color: string;
  readonly fields?: JsonObject;
}

export interface BoardSeed {
  readonly id: string;
  readonly name: string;
  readonly columns: readonly ColumnSeed[];
  /** Sem ele, o workspace ativo do e2e. */
  readonly workspaceId?: string;
  readonly codePrefix?: string;
  readonly labels?: readonly LabelRecord[];
  readonly doneColumnId?: string | null;
  readonly rules?: readonly string[];
  readonly cardTypes?: readonly CardTypeSeed[];
}

export function columnOfSeed(seed: ColumnSeed): ColumnRecord {
  return {
    id: seed.id,
    name: seed.name,
    wip: seed.wip === undefined ? null : { ...seed.wip },
    hidden: seed.hidden ?? false,
    locked: seed.locked ?? false,
    revision: 1,
  };
}

export function cardTypeOfSeed(seed: CardTypeSeed): CardTypeRecord {
  return {
    id: seed.id,
    name: seed.name,
    color: seed.color,
    fields: seed.fields ?? {},
    revision: 1,
  };
}

export interface CardOfSeedParams {
  readonly seed: CardSeed;
  readonly boardId: string;
  readonly columnId: string;
  readonly number: number;
}

export function cardOfSeed(params: CardOfSeedParams): CardRecord {
  const { seed, boardId, columnId, number } = params;
  return {
    id: seed.id ?? `card-${number}`,
    boardId,
    columnId,
    number,
    title: seed.title,
    description: seed.description ?? '',
    typeId: seed.typeId ?? null,
    fields: seed.fields ?? {},
    labelIds: [...(seed.labelIds ?? [])],
    dueDate: seed.dueDate ?? null,
    dueDone: false,
    checklist: (seed.checklist ?? []).map((item) => ({ ...item })),
    assigneeId: seed.assigneeId ?? null,
    parentId: seed.parentId ?? null,
    blockedBy: [...(seed.blockedBy ?? [])],
    relatedCardIds: [...(seed.relatedCardIds ?? [])],
    archived: null,
    legacyProcess: seed.legacyProcess ?? null,
    legacyStepOf: null,
    revision: 1,
    position: number,
  };
}

/** Os cards da semente do quadro, numerados na ordem em que aparecem nas colunas. */
export function cardsOfSeed(seed: BoardSeed): CardRecord[] {
  const cards: CardRecord[] = [];
  for (const column of seed.columns) {
    for (const entry of column.cards ?? []) {
      const cardSeed = typeof entry === 'string' ? { title: entry } : entry;
      cards.push(
        cardOfSeed({
          seed: cardSeed,
          boardId: seed.id,
          columnId: column.id,
          number: cards.length + 1,
        }),
      );
    }
  }
  return cards;
}
