import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { BoardCatalogApi } from '@/shared/api/board-catalog-api';
import type { LabelData } from '@/shared/api/board-contract';
import type { RevisedLabelData } from '@/shared/api/card-extras-contract';
import type { BoardLegacyApi } from '@/shared/api/legacy-api';
import { isRecord } from '@/shared/process/stored-values';

import {
  boardCards,
  cardTypeOf,
  type FakeBoard,
  type FakeCardType,
  refusal,
  summaryOf,
} from './fake-board-records';
import type { FakeWorld } from './fake-board-world';

interface CatalogEntry<T> {
  readonly board: FakeBoard;
  readonly entry: T;
}

function revisedLabel(board: FakeBoard, label: LabelData): RevisedLabelData {
  return { ...label, revision: board.revision };
}

/** Os tipos de cartão e as etiquetas do quadro, e o campo de transição dele. */
export function createFakeBoardCatalog(
  world: FakeWorld,
): BoardCatalogApi & BoardLegacyApi {
  const { handle, onBoard } = world;

  function onType<T>(
    request: {
      readonly boardId: string;
      readonly typeId: string;
      readonly revision?: number;
    },
    run: (found: CatalogEntry<FakeCardType>) => ApiResult<T>,
  ): ApiResult<T> {
    return onBoard(request.boardId, (board) => {
      const entry = board.cardTypes.find((item) => item.id === request.typeId);
      if (!entry) {
        return refusal(404, 'not_found');
      }
      if (
        request.revision !== undefined &&
        request.revision !== entry.revision
      ) {
        return refusal(412, 'precondition_failed');
      }
      return run({ board, entry });
    });
  }

  function onLabel<T>(
    request: {
      readonly boardId: string;
      readonly labelId: string;
      readonly revision?: number;
    },
    run: (found: CatalogEntry<LabelData>) => ApiResult<T>,
  ): ApiResult<T> {
    return onBoard(request.boardId, (board) => {
      const entry = board.labels.find((item) => item.id === request.labelId);
      if (!entry) {
        return refusal(404, 'not_found');
      }
      if (
        request.revision !== undefined &&
        request.revision !== board.revision
      ) {
        return refusal(412, 'precondition_failed');
      }
      return run({ board, entry });
    });
  }

  return {
    addCardType: (creation) =>
      handle({ method: 'addCardType', ...creation }, () =>
        onBoard(creation.boardId, (board) => {
          const type: FakeCardType = {
            id: world.nextId('t'),
            name: creation.name,
            color: creation.color,
            fields: creation.fields ?? {},
            revision: 1,
          };
          board.cardTypes.push(type);
          return succeeded(cardTypeOf(board, type));
        }),
      ),
    changeCardType: (change) =>
      handle({ method: 'changeCardType', ...change }, () =>
        onType(change, ({ board, entry }) => {
          entry.name = change.name ?? entry.name;
          entry.color = change.color ?? entry.color;
          entry.revision += 1;
          return succeeded(cardTypeOf(board, entry));
        }),
      ),
    defineCardTypeFields: (definition) =>
      handle({ method: 'defineCardTypeFields', ...definition }, () =>
        onType({ ...definition, revision: undefined }, ({ board, entry }) => {
          entry.fields = definition.fields;
          entry.revision += 1;
          return succeeded(cardTypeOf(board, entry));
        }),
      ),
    removeCardType: (removal) =>
      handle({ method: 'removeCardType', ...removal }, () =>
        onType(removal, ({ board, entry }) => {
          const inUse = boardCards(board).some(
            (card) => card.typeId === entry.id,
          );
          if (inUse) {
            return refusal(409, 'card_type_in_use');
          }
          board.cardTypes = board.cardTypes.filter((item) => item !== entry);
          return succeeded(undefined);
        }),
      ),
    addLabel: (creation) =>
      handle({ method: 'addLabel', ...creation }, () =>
        onBoard(creation.boardId, (board) => {
          const label: LabelData = {
            id: world.nextId('l'),
            name: creation.name,
            color: creation.color,
          };
          board.labels = [...board.labels, label];
          board.revision += 1;
          return succeeded(revisedLabel(board, label));
        }),
      ),
    changeLabel: (change) =>
      handle({ method: 'changeLabel', ...change }, () =>
        onLabel(change, ({ board, entry }) => {
          const label: LabelData = {
            id: entry.id,
            name: change.name ?? entry.name,
            color: change.color ?? entry.color,
          };
          board.labels = board.labels.map((item) =>
            item === entry ? label : item,
          );
          board.revision += 1;
          return succeeded(revisedLabel(board, label));
        }),
      ),
    removeLabel: (removal) =>
      handle({ method: 'removeLabel', ...removal }, () =>
        onLabel(removal, ({ board, entry }) => {
          board.labels = board.labels.filter((item) => item !== entry);
          for (const card of boardCards(board)) {
            card.labelIds = card.labelIds.filter((id) => id !== entry.id);
          }
          board.revision += 1;
          return succeeded(board.revision);
        }),
      ),
    storeLegacyBindings: (choice) =>
      handle({ method: 'storeLegacyBindings', ...choice }, () =>
        onBoard(choice.boardId, (board) => {
          board.legacyBindings = isRecord(choice.value) ? choice.value : null;
          board.revision += 1;
          return succeeded(summaryOf(board));
        }),
      ),
  };
}
