const PANEL_API_PREFIX = '/panel-api';
const WORKSPACE_API = /^\/panel-api\/v1\/workspaces\/[^/]+\//;
const PROCESS_AREA = /^(processes(\/|$)|node-types$)/;

/** As chamadas do painel à API dele, que passam pelo BFF na própria origem (`/panel-api/*`). */
export function isPanelApiCall(url: URL): boolean {
  return url.pathname.startsWith(`${PANEL_API_PREFIX}/`);
}

function workspaceAreaOf(url: URL): string | null {
  const found = WORKSPACE_API.exec(url.pathname);
  return found === null ? null : url.pathname.slice(found[0].length);
}

/** As chamadas do painel ao serviço `process`: os processos e o catálogo de nós do workspace. */
export function isProcessCall(url: URL): boolean {
  const area = workspaceAreaOf(url);
  return area !== null && PROCESS_AREA.test(area);
}

/** As chamadas do painel ao serviço `board`: o resto do que o BFF repassa em `/v1/workspaces/{id}/...`. */
export function isBoardCall(url: URL): boolean {
  return workspaceAreaOf(url) !== null && !isProcessCall(url);
}
