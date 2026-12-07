import { appConfig } from '@/core/config/app-config';

import type { ApiResult } from './api-result';
import { type BoardApi, createBoardApi } from './board-api';
import { type CardApi, createCardApi } from './card-api';
import { createHttpClient, type HttpClient } from './http-client';
import {
  createProcessDefinitionsApi,
  type ProcessDefinitionsApi,
} from './process-definitions-api';

/** Tudo o que o painel chama na API dele. */
export interface PanelApi {
  /** O quadro e as colunas no serviço `board`. */
  readonly board: BoardApi;
  /** Os cartões no serviço `board`. */
  readonly cards: CardApi;
  readonly processDefinitions: ProcessDefinitionsApi;
}

export interface PanelApiConfig {
  /** A API está ligada; com `false`, o quadro não abre, e as definições de processo ficam no navegador. */
  readonly enabled: boolean;
  /** Tempo limite de cada chamada, em milissegundos; sem ele, `PANEL_API_TIMEOUT_MS`. */
  readonly timeoutMs?: number;
  /** O `fetch` a usar no lugar do global. */
  readonly fetch?: typeof fetch;
}

/**
 * WHY: o BFF espera até 10 s pelo serviço e então responde `502`; o painel espera mais que ele, para mostrar o erro do
 * BFF, com o `code`, em vez do próprio tempo esgotado.
 */
export const PANEL_API_TIMEOUT_MS = 15_000;

/** O que as telas que leem quadros mostram com a API desligada: o quadro só existe no serviço `board`. */
export const PANEL_API_OFF_MESSAGE =
  'Os quadros precisam da API do painel, que está desligada neste ambiente.';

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
function withExpiryMessage<T>(result: ApiResult<T>): ApiResult<T> {
  if (result.ok || result.error.status !== UNAUTHORIZED) {
    return result;
  }
  return {
    ok: false,
    error: { ...result.error, message: SESSION_EXPIRED },
  };
}

function withSessionExpiry(client: HttpClient): HttpClient {
  return {
    request: async (request) =>
      withExpiryMessage(await client.request(request)),
    download: async (path) => withExpiryMessage(await client.download(path)),
  };
}

/** A API do painel pelo BFF; `null` com ela desligada. */
export function createPanelApi(config: PanelApiConfig): PanelApi | null {
  const { enabled, timeoutMs = PANEL_API_TIMEOUT_MS, fetch } = config;
  if (!enabled) {
    return null;
  }
  const client = withSessionExpiry(
    createHttpClient({ baseUrl: PANEL_API_ROUTE, timeoutMs, fetch }),
  );
  return {
    board: createBoardApi(client),
    cards: createCardApi(client),
    processDefinitions: createProcessDefinitionsApi(client),
  };
}

/** A API ligada por `NEXT_PUBLIC_PANEL_API`, a mesma para o painel inteiro; `null` com ela desligada. */
export const CONFIGURED_PANEL_API: PanelApi | null = createPanelApi({
  enabled: appConfig.panelApiEnabled,
});
