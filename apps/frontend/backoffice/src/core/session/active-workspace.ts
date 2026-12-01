import type { WorkspaceAccess } from './session';

/** Chave do `localStorage` onde o painel guarda o id do workspace escolhido. */
export const ACTIVE_WORKSPACE_STORAGE_KEY = 'backoffice-workspace';

export interface ActiveWorkspaceParams {
  readonly workspaces: readonly WorkspaceAccess[];
  readonly preferredId: string | null;
}

/**
 * O workspace escolhido, se a pessoa ainda participa dele; senão, o primeiro da lista. Sem workspaces, nenhum.
 *
 * WHY: o id guardado pode ser de um workspace que a pessoa perdeu, ou de outra pessoa no mesmo navegador.
 */
export function activeWorkspaceOf({
  workspaces,
  preferredId,
}: ActiveWorkspaceParams): WorkspaceAccess | undefined {
  const preferred = workspaces.find(
    (workspace) => workspace.id === preferredId,
  );
  return preferred ?? workspaces[0];
}
