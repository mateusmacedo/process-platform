import { withAccessFailures } from './access-failures';
import { type AssistanceApi, createAssistanceApi } from './assistance-api';
import { type AutomationApi, createAutomationApi } from './automation-api';
import { type BindingApi, createBindingApi } from './binding-api';
import { type BoardApi, createBoardApi } from './board-api';
import { type CardApi, createCardApi } from './card-api';
import { type ConnectionApi, createConnectionApi } from './connection-api';
import { createExplanationApi, type ExplanationApi } from './explanation-api';
import { withForbiddenReport } from './forbidden-responses';
import { createHttpClient } from './http-client';
import {
  createInboundIntegrationApi,
  type InboundIntegrationApi,
} from './inbound-integration-api';
import { createMigrationApi, type MigrationApi } from './migration-api';
import { createProcessApi, type ProcessApi } from './process-api';
import { createRunApi, type RunApi } from './run-api';
import { createTaskApi, type TaskApi } from './task-api';
import { createWebhookApi, type WebhookApi } from './webhook-api';

/** Tudo o que o painel chama na API dele. */
export interface PanelApi {
  /** O quadro e as colunas no serviço `board`. */
  readonly board: BoardApi;
  /** Os cartões no serviço `board`. */
  readonly cards: CardApi;
  /** As definições de processo, o rascunho e as versões no serviço `process`. */
  readonly processes: ProcessApi;
  /** Os vínculos entre o quadro e as versões publicadas dos processos, no serviço `board`. */
  readonly bindings: BindingApi;
  /** As tarefas humanas e a decisão de cada uma, no serviço `task`. */
  readonly tasks: TaskApi;
  /** As execuções, a linha do tempo de cada uma e os pedidos de cancelar, pausar e retomar, no serviço `run`. */
  readonly runs: RunApi;
  /** As conexões do espaço de trabalho (HTTP e e-mail) no serviço `process`. */
  readonly connections: ConnectionApi;
  /** As automações do quadro e os modelos pré-definidos no serviço `board`. */
  readonly automations: AutomationApi;
  /** As inscrições de webhook de saída do espaço no serviço `integration`. */
  readonly webhooks: WebhookApi;
  /** As integrações de entrada do espaço (evento de fora que cria cartão ou sinaliza execução) no serviço `integration`. */
  readonly inboundIntegrations: InboundIntegrationApi;
  /** As migrações de execuções entre versões (planos, análises e lotes) no serviço `run`. */
  readonly migrations: MigrationApi;
  /** A operação assistida do espaço (configuração e sugestões) no serviço `assistance`. */
  readonly assistance: AssistanceApi;
  /** A explicação do caminho de um cartão no serviço `assistance`. */
  readonly explanations: ExplanationApi;
}

export interface PanelApiConfig {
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

/**
 * WHY: o painel alcança a API dele pelo BFF, na própria origem (`/panel-api/*`): o BFF troca o cookie de sessão pelo
 * `Bearer` de quem está logado, e o navegador nunca chama o serviço direto nem guarda token.
 */
export const PANEL_API_ROUTE = '/panel-api';
/** A API do painel pelo BFF. */
export function createPanelApi(config: PanelApiConfig = {}): PanelApi {
  const { timeoutMs = PANEL_API_TIMEOUT_MS, fetch } = config;
  const client = withForbiddenReport(
    withAccessFailures(
      createHttpClient({ baseUrl: PANEL_API_ROUTE, timeoutMs, fetch }),
    ),
  );
  return {
    board: createBoardApi(client),
    cards: createCardApi(client),
    processes: createProcessApi(client),
    bindings: createBindingApi(client),
    tasks: createTaskApi(client),
    runs: createRunApi(client),
    connections: createConnectionApi(client),
    automations: createAutomationApi(client),
    webhooks: createWebhookApi(client),
    inboundIntegrations: createInboundIntegrationApi(client),
    migrations: createMigrationApi(client),
    assistance: createAssistanceApi(client),
    explanations: createExplanationApi(client),
  };
}

/** A API do painel, a mesma para o painel inteiro. */
export const CONFIGURED_PANEL_API: PanelApi = createPanelApi();
