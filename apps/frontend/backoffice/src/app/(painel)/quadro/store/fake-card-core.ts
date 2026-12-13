import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { CardData } from '@/shared/api/board-contract';
import type { CardApi } from '@/shared/api/card-api';
import { missingFields, withFieldChanges } from './fake-board-changes';
import {
  activeCards,
  boardCards,
  type FakeCard,
  type FakeColumn,
  isFull,
  NOT_FOUND,
  pageOf,
  refusal,
  STALE_REVISION,
} from './fake-board-records';
import { cardOf } from './fake-board-views';
import type { FakeWorld } from './fake-board-world';

export type FakeCardCoreApi = Pick<
  CardApi,
  'listCards' | 'createCard' | 'viewCard' | 'editCard' | 'moveCard'
>;

/** O card novo: a coluna e o título, e o que mais o chamador der; o resto fica com o padrão do serviço. */
export type CardDraft = Pick<FakeCard, 'columnId' | 'title'> &
  Partial<FakeCard>;

export interface BlankCardParams {
  readonly world: FakeWorld;
  readonly draft: CardDraft;
}

/** Um card em branco, no fim da coluna, com o próximo número da sequência. */
export function blankCard({ world, draft }: BlankCardParams): FakeCard {
  const number = world.sequence();
  return {
    id: `k-${number}`,
    number,
    description: '',
    typeId: null,
    fields: {},
    labelIds: [],
    dueDate: null,
    dueDone: false,
    checklist: [],
    assigneeId: null,
    parentId: null,
    blockedBy: [],
    relatedCardIds: [],
    archived: null,
    runId: null,
    startPending: false,
    delegatedTaskId: null,
    capacityWait: null,
    comments: [],
    attachments: [],
    revision: 1,
    ...draft,
  };
}

export interface CardInColumnParams {
  readonly column: FakeColumn;
  readonly card: FakeCard;
  /** O card logo depois do lugar do card; sem ele, o card vai para o fim. */
  readonly beforeCardId?: string;
}

/** A coluna com o card no lugar pedido. */
export function withCardInColumn({
  column,
  card,
  beforeCardId,
}: CardInColumnParams): FakeColumn {
  const cards = [...column.cards];
  const before = cards.findIndex((other) => other.id === beforeCardId);
  const at = before >= 0 ? before : cards.length;
  cards.splice(at, 0, card);
  return { ...column, cards };
}

export interface ChangedCardParams {
  readonly world: FakeWorld;
  readonly cardId: string;
  readonly change: (card: FakeCard) => FakeCard;
}

/** Grava o card mudado com a revisão nova e o devolve, como toda mudança de card faz. */
export function changedCard({
  world,
  cardId,
  change,
}: ChangedCardParams): ApiResult<CardData> {
  const found = world.changeCard({
    cardId,
    change: (card) => ({ ...change(card), revision: card.revision + 1 }),
  });
  if (!found) {
    return refusal(NOT_FOUND);
  }
  return succeeded(cardOf(found));
}

function listCardsRoute(world: FakeWorld): CardApi['listCards'] {
  return (listing) =>
    world.handle({
      call: { method: 'listCards' },
      run: () =>
        world.onColumn({
          columnId: listing.columnId,
          run: ({ board, column }) => {
            const page = pageOf({
              items: activeCards(column),
              cursor: listing.cursor,
              size: world.pageSize(),
            });
            const items = page.items.map((card) => cardOf({ board, card }));
            return succeeded({ items, nextCursor: page.nextCursor });
          },
        }),
    });
}

function createCardRoute(world: FakeWorld): CardApi['createCard'] {
  return (creation) =>
    world.handle({
      call: { method: 'createCard', ...creation },
      run: () =>
        world.onColumn({
          columnId: creation.columnId,
          run: ({ board, column }) => {
            if (isFull(column)) {
              return refusal({ status: 409, code: 'column_wip_limit' });
            }
            const parentId = creation.parentId ?? null;
            const known = boardCards(board).some(
              (card) => card.id === parentId,
            );
            if (parentId !== null && !known) {
              return refusal(NOT_FOUND);
            }
            const card = blankCard({
              world,
              draft: {
                columnId: column.id,
                title: creation.title.trim(),
                description: creation.description?.trim() ?? '',
                parentId,
              },
            });
            const placed = world.changeColumn({
              columnId: column.id,
              change: (current) => withCardInColumn({ column: current, card }),
            });
            return succeeded(cardOf({ board: placed?.board ?? board, card }));
          },
        }),
    });
}

function editCardRoute(world: FakeWorld): CardApi['editCard'] {
  return (edit) =>
    world.handle({
      call: { method: 'editCard', ...edit },
      run: () =>
        world.onCard({
          cardId: edit.cardId,
          run: ({ board, card }) => {
            if (edit.revision !== card.revision) {
              return refusal(STALE_REVISION);
            }
            const fields = withFieldChanges({
              current: card.fields,
              changes: edit.fields ?? {},
            });
            const type = board.cardTypes.find(
              (item) => item.id === card.typeId,
            );
            const missing = type ? missingFields({ type, values: fields }) : [];
            if (missing.length > 0) {
              return refusal({
                status: 422,
                code: 'invalid_card_fields',
                fields: missing,
              });
            }
            return changedCard({
              world,
              cardId: card.id,
              change: (current) => ({
                ...current,
                title: edit.title?.trim() ?? current.title,
                fields,
                description:
                  edit.description === undefined
                    ? current.description
                    : (edit.description?.trim() ?? ''),
              }),
            });
          },
        }),
    });
}

function moveCardRoute(world: FakeWorld): CardApi['moveCard'] {
  return (move) =>
    world.handle({
      call: { method: 'moveCard', ...move },
      run: () => {
        const from = world.findCard(move.cardId);
        const to = world.findColumn(move.columnId);
        if (!from || !to) {
          return refusal(NOT_FOUND);
        }
        if (from.column.locked || to.column.locked) {
          return refusal({ status: 409, code: 'column_locked' });
        }
        if (from.column.id !== to.column.id && isFull(to.column)) {
          return refusal({ status: 409, code: 'column_wip_limit' });
        }
        world.changeColumn({
          columnId: from.column.id,
          change: (column) => {
            const at = column.cards.findIndex(
              (card) => card.id === move.cardId,
            );
            const cards = column.cards.filter((_, index) => index !== at);
            return { ...column, cards };
          },
        });
        world.changeColumn({
          columnId: to.column.id,
          change: (column) =>
            withCardInColumn({
              column,
              card: from.card,
              beforeCardId: move.beforeCardId,
            }),
        });
        return changedCard({
          world,
          cardId: move.cardId,
          change: (card) => ({ ...card, columnId: to.column.id }),
        });
      },
    });
}

/** A leitura, a criação, a edição do texto e dos campos e a mudança de coluna do card. */
export function createFakeCardCore(world: FakeWorld): FakeCardCoreApi {
  return {
    listCards: listCardsRoute(world),
    createCard: createCardRoute(world),
    viewCard: ({ cardId }) =>
      world.handle({
        call: { method: 'viewCard' },
        run: () =>
          world.onCard({ cardId, run: (found) => succeeded(cardOf(found)) }),
      }),
    editCard: editCardRoute(world),
    moveCard: moveCardRoute(world),
  };
}
