import type { Page, Route } from '@playwright/test';

const PANEL_API_PREFIX = '/panel-api';
const DEFINITIONS_PREFIX = `${PANEL_API_PREFIX}/process-definitions`;

/** As chamadas do painel à API dele, que passam pelo BFF na própria origem (`/panel-api/*`). */
export function isPanelApiCall(url: URL): boolean {
  return url.pathname.startsWith(`${PANEL_API_PREFIX}/`);
}

/** As chamadas às definições de processo, as únicas que ainda vão ao mock. */
function isDefinitionsCall(url: URL): boolean {
  return (
    url.pathname === DEFINITIONS_PREFIX ||
    url.pathname.startsWith(`${DEFINITIONS_PREFIX}/`)
  );
}

interface MockUrlParams {
  readonly requestUrl: string;
  readonly apiUrl: string;
}

function mockUrlOf({ requestUrl, apiUrl }: MockUrlParams): string {
  const url = new URL(requestUrl);
  const path = url.pathname.slice(PANEL_API_PREFIX.length);
  return `${apiUrl}${path}${url.search}`;
}

export interface PanelApiRelayParams {
  readonly page: Page;
  /** Endereço base da API do painel, sem barra no fim; no e2e, o mock. */
  readonly apiUrl: string;
}

/**
 * WHY: o painel chama a API pelo BFF, e o e2e não sobe o BFF; este repasse faz o papel dele no navegador para as
 * definições de processo, levando a chamada ao mock no mesmo caminho sem o prefixo, com método, corpo e cabeçalhos
 * (`If-Match`, e o `x-mock-scenario` do `mockScenario`) na ida e a resposta inteira (`ETag`, `Location`) na volta. As
 * rotas do `board` não passam por aqui: o fake de `board-service/` responde a elas.
 */
export async function relayPanelApi({
  page,
  apiUrl,
}: PanelApiRelayParams): Promise<void> {
  await page.route(isDefinitionsCall, async (route: Route) => {
    const url = mockUrlOf({ requestUrl: route.request().url(), apiUrl });
    const response = await route.fetch({ url });
    await route.fulfill({ response });
  });
}
