import type { Session } from './session';

/**
 * A pessoa está logada, mas não administra a plataforma nem participa de nenhum workspace: não tem o que usar no
 * painel.
 *
 * NOTE: a sessão sem `workspaces` (a fixa) não conhece workspaces e nunca cai aqui.
 */
export function lacksWorkspace(session: Session): boolean {
  if (session.status !== 'ready' || !session.workspaces) {
    return false;
  }
  if (session.platformAdmin) {
    return false;
  }
  return session.workspaces.length === 0;
}
