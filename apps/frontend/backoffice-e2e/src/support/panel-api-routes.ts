const PANEL_API_PREFIX = '/panel-api';
const ACCESS_PREFIX = '/access';
const WORKSPACE_API = /^\/panel-api\/v1\/workspaces\/[^/]+\//;
const PROCESS_AREA =
  /^(processes(\/|$)|connections(\/|$)|partners(\/|$)|node-types$|activity-types$|schema-conversions$)/;
const RUN_AREA =
  /^(runs(\/|$)|incidents$|migration-plans(\/|$)|migration-batches(\/|$))/;
const CARD_RUNS = /^cards\/[^/]+\/runs$/;
const START_SUBSCRIPTIONS = /^boards\/[^/]+\/start-subscriptions$/;
const TASK_AREA = /^(tasks(\/|$)|me\/tasks$)/;
const INTEGRATION_AREA = /^(webhooks|inbound-integrations)(\/|$)/;
const ASSISTANCE_AREA = /^assistance(\/|$)/;
const READ_METHOD = 'GET';

/** Uma chamada do painel à API dele: o endereço e o método, que juntos dizem o serviço dono. */
export interface PanelCall {
  readonly url: URL;
  readonly method: string;
}

/** As chamadas do painel à API dele, que passam pelo BFF na própria origem (`/panel-api/*`). */
export function isPanelApiCall(url: URL): boolean {
  return url.pathname.startsWith(`${PANEL_API_PREFIX}/`);
}

function workspaceAreaOf(url: URL): string | null {
  const found = WORKSPACE_API.exec(url.pathname);
  return found === null ? null : url.pathname.slice(found[0].length);
}

/** As chamadas do painel ao serviço `process`: os processos, as conexões, os parceiros e os catálogos de nós e de atividades do workspace. */
export function isProcessCall({ url }: PanelCall): boolean {
  const area = workspaceAreaOf(url);
  return area !== null && PROCESS_AREA.test(area);
}

/**
 * As chamadas do painel ao serviço `run`: as execuções do workspace, os incidentes abertos dele (`incidents`) e a
 * leitura das execuções de um card e dos Inícios inscritos de um quadro (`start-subscriptions`). O `POST` do mesmo caminho do card é o início à mão, do `board`, como no BFF.
 */
export function isRunCall({ url, method }: PanelCall): boolean {
  const area = workspaceAreaOf(url);
  if (area === null) {
    return false;
  }
  return (
    RUN_AREA.test(area) ||
    ((CARD_RUNS.test(area) || START_SUBSCRIPTIONS.test(area)) &&
      method === READ_METHOD)
  );
}

/** As chamadas do painel ao serviço `task`: as tarefas do workspace, a caixa da pessoa (`me/tasks`) e as ações nelas. */
export function isTaskCall({ url }: PanelCall): boolean {
  const area = workspaceAreaOf(url);
  return area !== null && TASK_AREA.test(area);
}

/** As chamadas do painel ao serviço `board`: o resto do que o BFF repassa em `/v1/workspaces/{id}/...`. */
export function isBoardCall(call: PanelCall): boolean {
  const owned =
    isProcessCall(call) ||
    isRunCall(call) ||
    isTaskCall(call) ||
    isIntegrationCall(call) ||
    isAssistanceCall(call);
  return workspaceAreaOf(call.url) !== null && !owned;
}

/** As chamadas do painel ao serviço `assistance`: a configuração e as sugestões da operação assistida. */
export function isAssistanceCall({ url }: PanelCall): boolean {
  const area = workspaceAreaOf(url);
  return area !== null && ASSISTANCE_AREA.test(area);
}

/** As chamadas do painel ao serviço `integration`: as inscrições de webhook do workspace e as entregas delas. */
export function isIntegrationCall({ url }: PanelCall): boolean {
  const area = workspaceAreaOf(url);
  return area !== null && INTEGRATION_AREA.test(area);
}

/** As chamadas do painel à administração de acesso, que o BFF leva ao serviço `access` em `/access/*`, na própria origem. */
export function isAccessCall(url: URL): boolean {
  return url.pathname.startsWith(`${ACCESS_PREFIX}/`);
}
