import { appConfig } from '@/core/config/app-config';

import { type BoardsApi, createBoardsApi } from './boards-api';
import { createHttpClient, type HttpClient } from './http-client';
import {
  createProcessDefinitionsApi,
  type ProcessDefinitionsApi,
} from './process-definitions-api';

/** Tudo o que o painel chama na API dele. */
export interface PanelApi {
  readonly boards: BoardsApi;
  readonly processDefinitions: ProcessDefinitionsApi;
}

export interface PanelApiConfig {
  /** A API está ligada; com `false`, não há API e o painel guarda tudo no navegador. */
  readonly enabled: boolean;
  /** Tempo limite de cada chamada, em milissegundos. */
  readonly timeoutMs?: number;
  /** O `fetch` a usar no lugar do global. */
  readonly fetch?: typeof fetch;
}

/**
 * WHY: o painel alcança a API dele pelo BFF, na própria origem (`/panel-api/*`): o BFF troca o cookie de sessão pelo
 * `Bearer` de quem está logado, e o navegador nunca chama o serviço direto nem guarda token.
 */
const PANEL_API_ROUTE = '/panel-api';
const UNAUTHORIZED = 401;
const SESSION_EXPIRED = 'Sua sessão expirou. Entre de novo para continuar.';

/**
 * O 401 do BFF é a sessão que acabou; as telas mostram a mensagem do erro, então ela já sai com o texto de sessão
 * expirada, o mesmo da administração de acesso.
 */
function withSessionExpiry(client: HttpClient): HttpClient {
  return {
    async request(request) {
      const result = await client.request(request);
      if (result.ok || result.error.status !== UNAUTHORIZED) {
        return result;
      }
      return {
        ok: false,
        error: { ...result.error, message: SESSION_EXPIRED },
      };
    },
  };
}

/** A API do painel pelo BFF; `null` com ela desligada, quando o painel guarda tudo no navegador. */
export function createPanelApi(config: PanelApiConfig): PanelApi | null {
  const { enabled, timeoutMs, fetch } = config;
  if (!enabled) {
    return null;
  }
  const client = withSessionExpiry(
    createHttpClient({ baseUrl: PANEL_API_ROUTE, timeoutMs, fetch }),
  );
  return {
    boards: createBoardsApi(client),
    processDefinitions: createProcessDefinitionsApi(client),
  };
}

/** A API ligada por `NEXT_PUBLIC_PANEL_API`, a mesma para o painel inteiro; `null` com ela desligada. */
export const CONFIGURED_PANEL_API: PanelApi | null = createPanelApi({
  enabled: appConfig.panelApiEnabled,
});
