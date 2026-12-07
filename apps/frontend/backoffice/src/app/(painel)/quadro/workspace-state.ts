import { removeStorage } from './browser-storage';
import { boardStorageKey, type WorkspaceBoard } from './model/workspace';
import type { LoadPhase } from './store/load-phase';
import { boardViewKey } from './use-board-view';
import { collapsedLanesKey } from './use-collapsed-lanes';

export interface NewBoard {
  readonly name: string;
  readonly keyPrefix: string;
}

export interface BoardRename {
  readonly boardId: string;
  readonly name: string;
}

export interface WorkspaceCommands {
  /** Cria o quadro e o abre; devolve o id, ou `undefined` quando o nome veio vazio ou repetido, ou foi recusado. */
  readonly create: (board: NewBoard) => Promise<string | undefined>;
  readonly rename: (change: BoardRename) => void;
  /** Tira o quadro da lista e apaga as preferências de tela dele; o último quadro não sai. */
  readonly remove: (boardId: string) => void;
  readonly select: (boardId: string) => void;
}

/** A lista de quadros do workspace ativo, como a tela a mostra. */
export interface WorkspaceState {
  readonly boards: readonly WorkspaceBoard[];
  readonly activeId: string;
  /** A lista já foi lida. */
  readonly loaded: boolean;
  /** O que a tela mostra no lugar dos quadros: o carregamento, a falha da leitura ou os quadros. */
  readonly phase: LoadPhase;
  readonly retryLoad: () => void;
  /** Mudança na lista que o serviço recusou, em uma frase para a tela. */
  readonly failure: string | null;
  readonly dismissFailure: () => void;
  readonly commands: WorkspaceCommands;
}

/** Apaga as preferências de tela do quadro, que ficam sempre no navegador. */
export function eraseBoardPreferences(boardId: string): void {
  const key = boardStorageKey(boardId);
  removeStorage(collapsedLanesKey(key));
  removeStorage(boardViewKey(key));
}

export interface RestoredBoardParams {
  readonly boards: readonly WorkspaceBoard[];
  readonly board: WorkspaceBoard;
  /** Posição que o quadro tinha na lista. */
  readonly index: number;
}

/** A lista com o quadro de volta ao lugar dele, depois de uma exclusão que não deu certo. */
export function withRestoredBoard(
  params: RestoredBoardParams,
): readonly WorkspaceBoard[] {
  const { boards, board, index } = params;
  return [...boards.slice(0, index), board, ...boards.slice(index)];
}
