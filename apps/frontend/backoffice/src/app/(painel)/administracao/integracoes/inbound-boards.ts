import { type ApiResult, succeeded } from '@/shared/api/api-result';
import type { BoardApi } from '@/shared/api/board-api';
import type { BoardSummary, ColumnData } from '@/shared/api/board-contract';

/**
 * Os quadros do espaço para o seletor e para os nomes da lista. Lê só a primeira página: um espaço com mais quadros
 * que ela mostra o id do destino para os que ficam de fora, em vez de pedir todas as páginas.
 */
export async function readBoardChoices(
  board: BoardApi,
  workspaceId: string,
): Promise<ApiResult<readonly BoardSummary[]>> {
  const result = await board.listBoards({ workspaceId });
  return result.ok ? succeeded(result.value.items) : result;
}

/** As colunas de um quadro, lidas pela visão do quadro; o nome delas é o que a pessoa reconhece. */
export async function readColumnChoices(
  board: BoardApi,
  workspaceId: string,
  boardId: string,
): Promise<ApiResult<readonly ColumnData[]>> {
  const result = await board.viewBoard({ workspaceId, boardId });
  return result.ok ? succeeded(result.value.columns) : result;
}
