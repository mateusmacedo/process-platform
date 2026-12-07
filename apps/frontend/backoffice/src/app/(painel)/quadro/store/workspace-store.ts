import type { WorkspaceBoard } from '../model/workspace';
import type { BoardCommandStore } from './board-store';

/** O que a leitura da lista devolveu, que pode vir vazia; `message` é o motivo da falha para a tela. */
export type BoardListLoad =
  | { readonly kind: 'found'; readonly boards: readonly WorkspaceBoard[] }
  | { readonly kind: 'failed'; readonly message: string };

export interface BoardDraft {
  readonly name: string;
  readonly codePrefix: string;
  /** Chave da ação; a tela repete a mesma na nova tentativa da mesma criação. */
  readonly idempotencyKey?: string;
}

export interface BoardRenameRequest {
  readonly boardId: string;
  readonly name: string;
  readonly idempotencyKey?: string;
}

export interface BoardRemovalRequest {
  readonly boardId: string;
  readonly idempotencyKey?: string;
}

/** Como terminou a criação: o quadro com o id que o serviço deu, ou o motivo da recusa, para a tela. */
export type BoardCreationOutcome =
  | { readonly kind: 'created'; readonly board: WorkspaceBoard }
  | { readonly kind: 'refused'; readonly message: string };

/**
 * Porta dos quadros do workspace no serviço `board`: a lista (que pode vir vazia) e os comandos de criar, renomear e
 * excluir, que esperam a resposta do serviço, porque é ele quem dá o id e confere a permissão.
 */
export interface WorkspaceCommandStore {
  readonly loadList: () => Promise<BoardListLoad>;
  readonly create: (draft: BoardDraft) => Promise<BoardCreationOutcome>;
  /** Devolve o motivo da recusa, para a tela, ou `null` quando o serviço aceitou. */
  readonly rename: (request: BoardRenameRequest) => Promise<string | null>;
  readonly remove: (request: BoardRemovalRequest) => Promise<string | null>;
  /** O conteúdo do quadro; o mesmo id devolve sempre o mesmo objeto. */
  readonly board: (boardId: string) => BoardCommandStore;
}
