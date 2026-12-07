import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { CardData } from '@/shared/api/board-contract';
import type { CardApi } from '@/shared/api/card-api';

import {
  activeCards,
  boardCards,
  cardOf,
  type FakeCard,
  type FoundCard,
  isFull,
  missingFields,
  pageOf,
  refusal,
  withFieldChanges,
} from './fake-board-records';
import type { FakeWorld } from './fake-board-world';

export type FakeCardCoreApi = Pick<
  CardApi,
  'listCards' | 'createCard' | 'viewCard' | 'editCard' | 'moveCard'
>;

/** Um card em branco, no fim da coluna, com o próximo número da sequência. */
export function blankCard(
  world: FakeWorld,
  fields: Pick<FakeCard, 'columnId' | 'title'> & Partial<FakeCard>,
): FakeCard {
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
    legacyProcess: null,
    legacyStepOf: null,
    comments: [],
    attachments: [],
    revision: 1,
    ...fields,
  };
}

/** O card com a revisão nova, como toda mudança de card devolve. */
export function changedCard(found: FoundCard): ApiResult<CardData> {
  found.card.revision += 1;
  return succeeded(cardOf(found.board, found.card));
}

/** A leitura, a criação, a edição do texto e dos campos e a mudança de coluna do card. */
export function createFakeCardCore(world: FakeWorld): FakeCardCoreApi {
  const { handle, onColumn, onCard } = world;
  return {
    listCards: (listing) =>
      handle({ method: 'listCards' }, () =>
        onColumn(listing.columnId, ({ board, column }) => {
          const page = pageOf(
            activeCards(column),
            listing.cursor,
            world.settings.pageSize,
          );
          const items = page.items.map((card) => cardOf(board, card));
          return succeeded({ items, nextCursor: page.nextCursor });
        }),
      ),
    createCard: (creation) =>
      handle({ method: 'createCard', ...creation }, () =>
        onColumn(creation.columnId, ({ board, column }) => {
          if (isFull(column)) {
            return refusal(409, 'column_wip_limit');
          }
          const parentId = creation.parentId ?? null;
          const known = boardCards(board).some((card) => card.id === parentId);
          if (parentId !== null && !known) {
            return refusal(404, 'not_found');
          }
          const card = blankCard(world, {
            columnId: column.id,
            title: creation.title.trim(),
            description: creation.description?.trim() ?? '',
            parentId,
          });
          column.cards.push(card);
          return succeeded(cardOf(board, card));
        }),
      ),
    viewCard: ({ cardId }) =>
      handle({ method: 'viewCard' }, () =>
        onCard(cardId, ({ board, card }) => succeeded(cardOf(board, card))),
      ),
    editCard: (edit) =>
      handle({ method: 'editCard', ...edit }, () =>
        onCard(edit.cardId, (found) => {
          const { board, card } = found;
          if (edit.revision !== card.revision) {
            return refusal(412, 'precondition_failed');
          }
          const fields = withFieldChanges(card.fields, edit.fields ?? {});
          const type = board.cardTypes.find((item) => item.id === card.typeId);
          const missing = type ? missingFields(type, fields) : [];
          if (missing.length > 0) {
            return refusal(422, 'invalid_card_fields', missing);
          }
          card.title = edit.title?.trim() ?? card.title;
          card.fields = fields;
          if (edit.description !== undefined) {
            card.description = edit.description?.trim() ?? '';
          }
          return changedCard(found);
        }),
      ),
    moveCard: (move) =>
      handle({ method: 'moveCard', ...move }, () => {
        const from = world.findCard(move.cardId);
        const to = world.findColumn(move.columnId);
        if (!from || !to) {
          return refusal(404, 'not_found');
        }
        if (from.column.locked || to.column.locked) {
          return refusal(409, 'column_locked');
        }
        if (from.column !== to.column && isFull(to.column)) {
          return refusal(409, 'column_wip_limit');
        }
        from.column.cards = from.column.cards.filter(
          (card) => card !== from.card,
        );
        const before = to.column.cards.findIndex(
          (card) => card.id === move.beforeCardId,
        );
        const at = before >= 0 ? before : to.column.cards.length;
        to.column.cards.splice(at, 0, from.card);
        from.card.columnId = to.column.id;
        return changedCard(from);
      }),
  };
}
