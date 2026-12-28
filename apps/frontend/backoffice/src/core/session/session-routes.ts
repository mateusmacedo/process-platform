/** Página do painel para quem não está logado. O BFF volta para ela com `?erro=` quando o login falha. */
export const SIGN_IN_PAGE = '/entrar';

/** Página do painel para quem está logado, mas não participa de nenhum workspace. */
export const NO_ACCESS_PAGE = '/sem-acesso';

/** Rota do BFF que inicia o login no provedor de identidade. */
export const SIGN_IN_ROUTE = '/auth/login';

/** Telas do painel para quem ainda não entrou; o `proxy.ts` as libera sem cookie de sessão. */
export const NEW_PASSWORD_PAGE = `${SIGN_IN_PAGE}/nova-senha`;
export const RECOVER_PASSWORD_PAGE = `${SIGN_IN_PAGE}/recuperar-senha`;

const PANEL_HOME = '/';

/**
 * Só um caminho do próprio painel serve de destino depois do login. O BFF confere de novo; aqui a checagem evita
 * montar um link com endereço de outro site.
 */
export function panelPathOrHome(path: string | null | undefined): string {
  if (!path?.startsWith('/')) {
    return PANEL_HOME;
  }
  if (path.startsWith('//') || path.startsWith('/\\')) {
    return PANEL_HOME;
  }
  return path;
}

export function signInRouteUrl(returnTo: string | null | undefined): string {
  return withReturnTo(SIGN_IN_ROUTE, returnTo);
}

export function signInPageUrl(returnTo: string | null | undefined): string {
  return withReturnTo(SIGN_IN_PAGE, returnTo);
}

export function newPasswordPageUrl(
  returnTo: string | null | undefined,
): string {
  return withReturnTo(NEW_PASSWORD_PAGE, returnTo);
}

function withReturnTo(
  target: string,
  returnTo: string | null | undefined,
): string {
  const destination = panelPathOrHome(returnTo);
  if (destination === PANEL_HOME) {
    return target;
  }
  return `${target}?returnTo=${encodeURIComponent(destination)}`;
}
