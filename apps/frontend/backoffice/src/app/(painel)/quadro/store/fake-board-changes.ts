import type { CardFieldValue } from '@/shared/api/board-contract';
import type { ProblemField } from '@/shared/api/problem';

import type {
  FakeBoard,
  FakeCard,
  FakeCardType,
  FakeColumn,
} from './fake-board-records';

type FieldValues = Readonly<Record<string, CardFieldValue>>;

export interface MissingFieldsParams {
  readonly type: FakeCardType;
  readonly values: FieldValues;
}

/** Os campos obrigatórios do tipo que ficaram sem valor. */
export function missingFields({
  type,
  values,
}: MissingFieldsParams): ProblemField[] {
  const required = Array.isArray(type.fields.required)
    ? type.fields.required
    : [];
  const missing: ProblemField[] = [];
  for (const name of required) {
    if (typeof name === 'string' && !Object.hasOwn(values, name)) {
      missing.push({ name, message: 'campo obrigatório' });
    }
  }
  return missing;
}

export interface FieldChangesParams {
  readonly current: FieldValues;
  readonly changes: Readonly<Record<string, CardFieldValue | null>>;
}

/** Os valores dos campos com as mudanças pedidas; `null` tira o valor do campo. */
export function withFieldChanges({
  current,
  changes,
}: FieldChangesParams): FieldValues {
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

export interface ColumnChangeParams {
  readonly board: FakeBoard;
  readonly columnId: string;
  readonly change: (column: FakeColumn) => FakeColumn;
}

/** O quadro com a coluna trocada pela versão mudada; as outras ficam como estão. */
export function withColumnChanged({
  board,
  columnId,
  change,
}: ColumnChangeParams): FakeBoard {
  const columns = board.columns.map((column) =>
    column.id === columnId ? change(column) : column,
  );
  return { ...board, columns };
}

export interface CardChangeParams {
  readonly board: FakeBoard;
  readonly cardId: string;
  readonly change: (card: FakeCard) => FakeCard;
}

interface CardSpot {
  readonly columnIndex: number;
  readonly cardIndex: number;
}

interface CardIdParams {
  readonly board: FakeBoard;
  readonly cardId: string;
}

/** Onde está o primeiro card com o id, o mesmo que a busca do serviço simulado acha. */
function cardSpot({ board, cardId }: CardIdParams): CardSpot | undefined {
  for (let columnIndex = 0; columnIndex < board.columns.length; columnIndex++) {
    const cards = board.columns[columnIndex].cards;
    const cardIndex = cards.findIndex((card) => card.id === cardId);
    if (cardIndex >= 0) {
      return { columnIndex, cardIndex };
    }
  }
  return undefined;
}

/** O quadro com o card trocado pela versão mudada, na mesma coluna e no mesmo lugar; os outros ficam como estão. */
export function withCardChanged({
  board,
  cardId,
  change,
}: CardChangeParams): FakeBoard {
  const spot = cardSpot({ board, cardId });
  if (!spot) {
    return board;
  }
  const column = board.columns[spot.columnIndex];
  const cards = column.cards.map((card, index) =>
    index === spot.cardIndex ? change(card) : card,
  );
  const columns = board.columns.map((other, index) =>
    index === spot.columnIndex ? { ...column, cards } : other,
  );
  return { ...board, columns };
}

export interface WithoutIdParams {
  readonly ids: readonly string[];
  readonly id: string;
}

export function withoutId({ ids, id }: WithoutIdParams): string[] {
  return ids.filter((other) => other !== id);
}
