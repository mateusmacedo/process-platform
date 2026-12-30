/** Parâmetro do endereço com o espaço de trabalho (`?espaco=<id>`), em todas as telas do painel. */
export const WORKSPACE_PARAM = 'espaco';

const PARSING_ORIGIN = 'https://painel.invalid';

/** O endereço de uma tela do painel com o espaço; sem espaço, o endereço como veio. */
export function withWorkspace(
  href: string,
  workspaceId: string | undefined,
): string {
  if (workspaceId === undefined) {
    return href;
  }
  const url = new URL(href, PARSING_ORIGIN);
  url.searchParams.set(WORKSPACE_PARAM, workspaceId);
  return `${url.pathname}${url.search}${url.hash}`;
}

/** O espaço pedido por um caminho com query, como `/quadro?espaco=w-1`; `null` quando ele não pede nenhum. */
export function requestedWorkspaceOf(path: string): string | null {
  const url = new URL(path, PARSING_ORIGIN);
  return url.searchParams.get(WORKSPACE_PARAM) || null;
}

/**
 * Põe o espaço no endereço aberto, sem recarregar nem criar entrada no histórico.
 *
 * WHY: o estado `null` faz o Next copiar o estado dele e atualizar o `useSearchParams`; repassar o `history.state`
 * deixaria o roteador com o endereço antigo.
 */
export function writeWorkspaceAddress(workspaceId: string): void {
  const { pathname, search, hash } = window.location;
  window.history.replaceState(
    null,
    '',
    withWorkspace(`${pathname}${search}${hash}`, workspaceId),
  );
}
