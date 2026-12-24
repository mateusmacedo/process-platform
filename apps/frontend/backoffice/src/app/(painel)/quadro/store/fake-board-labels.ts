import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { BoardCatalogApi } from '@/shared/api/board-catalog-api';
import type { LabelData } from '@/shared/api/board-contract';
import type { RevisedLabelData } from '@/shared/api/card-extras-contract';

import { foldedText } from '@/shared/process/text-match';
import {
  CONFLICT,
  type FakeBoard,
  type FakeColumn,
  NOT_FOUND,
  refusal,
  STALE_REVISION,
} from './fake-board-records';
import type { FakeWorld } from './fake-board-world';
import type { CatalogRequest, OnEntryParams } from './fake-catalog-entries';

interface LabelNameParams {
  readonly board: FakeBoard;
  readonly name: string;
}

/** Outra etiqueta do quadro já usa o nome, sem contar espaços nas pontas, maiúsculas e acentos, como o serviço compara. */
function labelNameTaken(params: LabelNameParams): boolean {
  const wanted = foldedText(params.name.trim());
  return params.board.labels.some(
    (label) => foldedText(label.name.trim()) === wanted,
  );
}

interface RevisedLabelParams {
  readonly board: FakeBoard;
  readonly label: LabelData;
}

function revisedLabel({ board, label }: RevisedLabelParams): RevisedLabelData {
  return { ...label, revision: board.revision };
}

type LabelsApi = Pick<
  BoardCatalogApi,
  'addLabel' | 'changeLabel' | 'removeLabel'
>;

interface LabelRequest extends CatalogRequest {
  readonly labelId: string;
}

function onLabel<T>({
  world,
  request,
  run,
}: OnEntryParams<LabelRequest, LabelData, T>): ApiResult<T> {
  return world.onBoard({
    boardId: request.boardId,
    run: (board) => {
      const entry = board.labels.find((item) => item.id === request.labelId);
      if (!entry) {
        return refusal(NOT_FOUND);
      }
      if (
        request.revision !== undefined &&
        request.revision !== board.revision
      ) {
        return refusal(STALE_REVISION);
      }
      return run({ board, entry });
    },
  });
}

interface LabelsChangeParams {
  readonly world: FakeWorld;
  readonly board: FakeBoard;
  readonly labels: readonly LabelData[];
}

/** Grava o catálogo novo de etiquetas, que muda a revisão do quadro, e devolve o quadro gravado. */
function withLabels({ world, board, labels }: LabelsChangeParams): FakeBoard {
  const next = { ...board, labels, revision: board.revision + 1 };
  world.saveBoard(next);
  return next;
}

interface LabelRemovalParams {
  readonly board: FakeBoard;
  readonly labelId: string;
}

function columnsWithoutLabel({
  board,
  labelId,
}: LabelRemovalParams): FakeColumn[] {
  return board.columns.map((column) => ({
    ...column,
    cards: column.cards.map((card) => ({
      ...card,
      labelIds: card.labelIds.filter((id) => id !== labelId),
    })),
  }));
}

function removeLabelRoute(world: FakeWorld): BoardCatalogApi['removeLabel'] {
  return (removal) =>
    world.handle({
      call: { method: 'removeLabel', ...removal },
      run: () =>
        onLabel({
          world,
          request: removal,
          run: ({ board, entry }) => {
            const columns = columnsWithoutLabel({ board, labelId: entry.id });
            const labels = board.labels.filter((item) => item.id !== entry.id);
            const next = withLabels({
              world,
              board: { ...board, columns },
              labels,
            });
            return succeeded(next.revision);
          },
        }),
    });
}

/** As etiquetas do quadro, cujo catálogo muda a revisão dele. */
export function createFakeBoardLabels(world: FakeWorld): LabelsApi {
  return {
    addLabel: (creation) =>
      world.handle({
        call: { method: 'addLabel', ...creation },
        run: () =>
          world.onBoard({
            boardId: creation.boardId,
            run: (board) => {
              if (labelNameTaken({ board, name: creation.name })) {
                return refusal(CONFLICT);
              }
              const label: LabelData = {
                id: world.nextId('l'),
                name: creation.name,
                color: creation.color,
              };
              const labels = [...board.labels, label];
              const next = withLabels({ world, board, labels });
              return succeeded(revisedLabel({ board: next, label }));
            },
          }),
      }),
    changeLabel: (change) =>
      world.handle({
        call: { method: 'changeLabel', ...change },
        run: () =>
          onLabel({
            world,
            request: change,
            run: ({ board, entry }) => {
              const label: LabelData = {
                id: entry.id,
                name: change.name ?? entry.name,
                color: change.color ?? entry.color,
              };
              const labels = board.labels.map((item) =>
                item.id === entry.id ? label : item,
              );
              const next = withLabels({ world, board, labels });
              return succeeded(revisedLabel({ board: next, label }));
            },
          }),
      }),
    removeLabel: removeLabelRoute(world),
  };
}
