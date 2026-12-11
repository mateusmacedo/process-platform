import type { Session } from './session';

export interface SessionAllowsParams {
  /** A sessão de quem está logado; `null` fora de uma sessão. */
  readonly session: Session | null;
  /** A permissão no formato `<recurso>:<ação>`, no workspace ativo. */
  readonly permission: string;
}

/**
 * Se a sessão tem a permissão no workspace ativo; quem administra a plataforma tem todas. É conveniência de tela: a
 * autorização de verdade é do servidor.
 */
export function sessionAllows(params: SessionAllowsParams): boolean {
  const { session, permission } = params;
  if (session === null) {
    return false;
  }
  return session.platformAdmin === true || session.permissions.has(permission);
}
