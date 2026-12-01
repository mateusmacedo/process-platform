import {
  collectRuns,
  type LoadedBoardRuns,
} from '@/shared/process/board-runs-source';

import {
  type BoardsAccess,
  type BoardsState,
  useBoardsReading,
} from '../use-boards-reading';

/** O que a tela sabe das execuções em andamento. */
export type BoardRunsState = BoardsState<LoadedBoardRuns>;

export type BoardRunsAccess = BoardsAccess<LoadedBoardRuns>;

/** Execuções em andamento de todos os quadros, lidas como `useBoardsReading` descreve. */
export function useBoardRuns(): BoardRunsAccess {
  return useBoardsReading(collectRuns);
}
