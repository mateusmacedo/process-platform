import { foldedText } from '@/shared/process/text-match';

/** Um quadro na lista de quadros do workspace. */
export interface WorkspaceBoard {
  readonly id: string;
  readonly name: string;
}

/** Quadro do endereço do diagrama quando a página não pede nenhum. */
export const DEFAULT_BOARD_ID = 'board-1';

/** Chave das preferências de tela do quadro no navegador, como a visão e as colunas recolhidas. */
export function boardStorageKey(boardId: string): string {
  return `backoffice:quadro:${boardId}:v1`;
}

export interface ValidBoardNameParams {
  readonly boards: readonly WorkspaceBoard[];
  readonly name: string;
  readonly boardId?: string;
}

/** Nome sem espaços nas pontas; `null` quando vazio ou igual ao de outro quadro (sem contar maiúsculas e acentos). */
export function validBoardName(params: ValidBoardNameParams): string | null {
  const name = params.name.trim();
  const taken = params.boards.some(
    (board) =>
      board.id !== params.boardId &&
      foldedText(board.name) === foldedText(name),
  );
  return name && !taken ? name : null;
}

export interface NeighborBoardParams {
  readonly before: readonly WorkspaceBoard[];
  readonly after: readonly WorkspaceBoard[];
  readonly boardId: string;
}

/** Quadro que fica aberto quando o quadro de `boardId` some: o vizinho da esquerda, ou o primeiro. */
export function neighborBoard(params: NeighborBoardParams): string | undefined {
  const { before, after, boardId } = params;
  const stillThere = after.some((board) => board.id === boardId);
  if (stillThere) {
    return boardId;
  }
  const removedIndex = before.findIndex((board) => board.id === boardId);
  for (let index = removedIndex - 1; index >= 0; index -= 1) {
    const candidate = before[index];
    if (candidate && after.includes(candidate)) {
      return candidate.id;
    }
  }
  return after[0]?.id;
}
