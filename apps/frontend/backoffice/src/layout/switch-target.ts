import { withWorkspace } from '@/core/session/panel-address';
import { NO_ACCESS_PAGE } from '@/core/session/session-routes';

import { activeHref, navItems } from './nav';

/** WHY: a tela de um espaço administrado mostra o do `id` no endereço, e não o ativo; a troca não a move. */
const WORKSPACE_ADMIN_PAGE = '/administracao/espacos/espaco';

export interface SwitchTargetParams {
  readonly pathname: string;
  /** A query do endereço aberto, como `?id=w-1`. */
  readonly search: string;
  readonly workspaceId: string;
}

/**
 * Para onde a troca leva: a raiz da seção atual no espaço novo, sem o quadro, o cartão, a execução ou o processo do
 * espaço anterior.
 */
export function switchTarget({
  pathname,
  search,
  workspaceId,
}: SwitchTargetParams): string {
  if (pathname === WORKSPACE_ADMIN_PAGE) {
    return withWorkspace(`${pathname}${search}`, workspaceId);
  }
  if (pathname === NO_ACCESS_PAGE) {
    return withWorkspace('/', workspaceId);
  }
  const section = activeHref({ pathname, items: navItems }) ?? pathname;
  return withWorkspace(section, workspaceId);
}
