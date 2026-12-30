import type { WorkspaceAccess } from '@/core/session/session';
import { normalizedText } from '@/shared/process/text-match';

export interface WorkspaceChoicesParams {
  readonly workspaces: readonly WorkspaceAccess[];
  readonly recentIds: readonly string[];
  readonly query: string;
}

/** Os espaços que casam com a busca, sem acento nem caixa: os últimos usados primeiro, o resto pelo nome. */
export function workspaceChoices({
  workspaces,
  recentIds,
  query,
}: WorkspaceChoicesParams): readonly WorkspaceAccess[] {
  const wanted = normalizedText(query);
  const matches = workspaces.filter((workspace) =>
    normalizedText(workspace.name).includes(wanted),
  );
  const rank = (workspace: WorkspaceAccess): number => {
    const position = recentIds.indexOf(workspace.id);
    return position === -1 ? recentIds.length : position;
  };
  return matches.sort(
    (first, second) =>
      rank(first) - rank(second) ||
      first.name.localeCompare(second.name, 'pt-BR'),
  );
}
