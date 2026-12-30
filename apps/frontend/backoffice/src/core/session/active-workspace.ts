import type { WorkspaceAccess } from './session';

/** Chave do `sessionStorage` onde cada aba guarda o id do espaço em que está. */
export const TAB_WORKSPACE_STORAGE_KEY = 'backoffice-workspace';

/** Chave do `sessionStorage` com o id da pessoa que usou o espaço guardado: outra pessoa na mesma aba não o herda. */
export const TAB_OWNER_STORAGE_KEY = 'backoffice-workspace-person';

export interface ActiveWorkspaceParams {
  readonly workspaces: readonly WorkspaceAccess[];
  /** O espaço pedido pelo endereço (`?espaco=`). */
  readonly addressId: string | null;
  /** O espaço que esta aba usava. */
  readonly tabId: string | null;
  /** Os últimos usados guardados na conta, do mais novo para o mais antigo. */
  readonly accountIds?: readonly string[];
}

export interface ResolvedWorkspace {
  readonly workspace?: WorkspaceAccess;
  /** O espaço que a aba usava e que a pessoa deixou de alcançar. */
  readonly lostId?: string;
  /** O espaço que o endereço pede e a pessoa não alcança; nenhum outro toma o lugar dele. */
  readonly refusedId?: string;
}

/**
 * O espaço em uso, nesta ordem: o do endereço, o da aba, o último da conta e o primeiro da lista. Id da aba ou da
 * conta que a pessoa não alcança é pulado.
 *
 * WHY: o espaço é o contexto dos dados e nunca muda sem a pessoa escolher; um endereço alheio deixa a sessão sem espaço.
 * O endereço com o espaço que a aba usava é perda de acesso, e não recusa.
 */
export function resolveActiveWorkspace({
  workspaces,
  addressId,
  tabId,
  accountIds = [],
}: ActiveWorkspaceParams): ResolvedWorkspace {
  const reachable = (id: string | null): WorkspaceAccess | undefined =>
    workspaces.find((workspace) => workspace.id === id);
  const fromAddress = reachable(addressId);
  if (fromAddress) {
    return { workspace: fromAddress };
  }
  const foreignAddress = addressId !== null && addressId !== tabId;
  if (foreignAddress && workspaces.length > 0) {
    return { refusedId: addressId };
  }
  const fromTab = reachable(tabId);
  if (fromTab) {
    return { workspace: fromTab };
  }
  const fromAccount = accountIds.map(reachable).find(Boolean);
  const workspace = fromAccount ?? workspaces[0];
  if (tabId === null || workspaces.length === 0) {
    return { workspace };
  }
  return { workspace, lostId: tabId };
}
