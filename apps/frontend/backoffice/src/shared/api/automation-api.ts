import { type ApiResult, failed, succeeded } from './api-result';
import {
  type AutomationData,
  type AutomationDefinitionData,
  type AutomationRunResultData,
  type AutomationTemplateData,
  type AutomationTestData,
  toAutomation,
  toAutomations,
  toRunResult,
  toTemplates,
} from './automation-contract';
import {
  type AutomationExecutionData,
  toExecutionPage,
} from './automation-execution-contract';
import type { Page } from './board-contract';
import {
  boardPath,
  type CallParams,
  type Command,
  call,
  commandHeaders,
  type InWorkspace,
  nothing,
  type OnBoard,
  segment,
  withQuery,
  workspacePath,
} from './board-routes';
import type { HttpClient } from './http-client';

/** Uma automação com a revisão que veio no `ETag`: o `board` não a repete no corpo, e o `If-Match` a usa. */
export interface AutomationRecord {
  readonly automation: AutomationData;
  readonly revision: number | null;
}

export interface OnAutomation extends OnBoard {
  readonly automationId: string;
}

/** Uma página do histórico: sem `cursor`, a primeira; o `nextCursor` da resposta pede a seguinte. */
export interface AutomationExecutionListing extends OnAutomation {
  readonly cursor?: string;
}

/** A criação: a definição inteira, com a chave da intenção. */
export interface AutomationCreation extends OnBoard, Command {
  readonly definition: AutomationDefinitionData;
}

/**
 * A alteração manda a definição inteira (o `PATCH` substitui tudo, não mescla), com a revisão lida em `If-Match`.
 * Ligar ou desligar uma automação passa por aqui, com a definição lida e o campo `enabled` trocado.
 */
export interface AutomationChange extends OnAutomation, Command {
  readonly revision: number;
  readonly definition: AutomationDefinitionData;
}

/** A remoção, com a revisão lida em `If-Match`. */
export interface AutomationRemoval extends OnAutomation, Command {
  readonly revision: number;
}

/**
 * O teste a seco de uma automação já gravada: nada é gravado, e a chave da intenção só protege de uma repetição. O
 * serviço só aceita o teste sob a automação, então uma definição ainda não gravada não tem como ser testada.
 */
export interface AutomationTest extends OnAutomation, Command {
  readonly test: AutomationTestData;
}

interface AutomationResult {
  readonly value: AutomationData;
  readonly revision: number | null;
}

/** As automações de um quadro, e os modelos pré-definidos do espaço, no serviço `board`, pelo BFF. */
export interface AutomationApi {
  readonly listAutomations: (
    on: OnBoard,
  ) => Promise<ApiResult<readonly AutomationData[]>>;
  readonly listTemplates: (
    on: InWorkspace,
  ) => Promise<ApiResult<readonly AutomationTemplateData[]>>;
  readonly getAutomation: (
    on: OnAutomation,
  ) => Promise<ApiResult<AutomationRecord>>;
  readonly createAutomation: (
    creation: AutomationCreation,
  ) => Promise<ApiResult<AutomationRecord>>;
  readonly changeAutomation: (
    change: AutomationChange,
  ) => Promise<ApiResult<AutomationRecord>>;
  readonly removeAutomation: (
    removal: AutomationRemoval,
  ) => Promise<ApiResult<undefined>>;
  readonly testAutomation: (
    test: AutomationTest,
  ) => Promise<ApiResult<AutomationRunResultData>>;
  readonly listExecutions: (
    listing: AutomationExecutionListing,
  ) => Promise<ApiResult<Page<AutomationExecutionData>>>;
}

/**
 * WHY: o OpenAPI do board não marca campo como anulável, então a chave com `null` sai do corpo: a ausência é o valor
 * vazio que o contrato aceita (a condição sem texto, o alvo sem id).
 */
export function withoutNulls(value: unknown): unknown {
  if (Array.isArray(value)) {
    return value.map(withoutNulls);
  }
  if (value === null || typeof value !== 'object') {
    return value;
  }
  const kept: Record<string, unknown> = {};
  for (const [key, item] of Object.entries(value)) {
    if (item !== null && item !== undefined) {
      kept[key] = withoutNulls(item);
    }
  }
  return kept;
}

function automationsPath(on: OnBoard): string {
  return `${boardPath(on)}/automations`;
}

function automationPath(on: OnAutomation): string {
  return `${automationsPath(on)}/${segment(on.automationId)}`;
}

function templatesPath(on: InWorkspace): string {
  return `${workspacePath(on)}/automation-templates`;
}

/**
 * WHY: o `board` devolve a revisão só no `ETag` da automação, e não no corpo. Por isso a chamada leva a revisão junto
 * do valor, em vez de descartá-la como faz `call`.
 */
async function callWithRevision(
  params: CallParams<AutomationData>,
): Promise<ApiResult<AutomationResult>> {
  const { client, request, read } = params;
  const result = await client.request(request);
  if (!result.ok) {
    return result;
  }
  const value = read(result.value.body);
  if (value === null) {
    return failed({ kind: 'unexpected', status: result.value.status });
  }
  return succeeded({ value, revision: result.value.revision });
}

function toRecord(
  result: ApiResult<AutomationResult>,
): ApiResult<AutomationRecord> {
  if (!result.ok) {
    return result;
  }
  return succeeded({
    automation: result.value.value,
    revision: result.value.revision,
  });
}

/** O cliente das automações sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createAutomationApi(client: HttpClient): AutomationApi {
  return {
    listAutomations: (on) =>
      call({
        client,
        request: { method: 'GET', path: automationsPath(on) },
        read: toAutomations,
      }),
    listTemplates: (on) =>
      call({
        client,
        request: { method: 'GET', path: templatesPath(on) },
        read: toTemplates,
      }),
    getAutomation: async (on) =>
      toRecord(
        await callWithRevision({
          client,
          request: { method: 'GET', path: automationPath(on) },
          read: toAutomation,
        }),
      ),
    createAutomation: async (creation) =>
      toRecord(
        await callWithRevision({
          client,
          request: {
            method: 'POST',
            path: automationsPath(creation),
            body: withoutNulls(creation.definition),
            idempotencyKey: creation.idempotencyKey,
          },
          read: toAutomation,
        }),
      ),
    changeAutomation: async (change) =>
      toRecord(
        await callWithRevision({
          client,
          request: {
            method: 'PATCH',
            path: automationPath(change),
            body: withoutNulls(change.definition),
            ...commandHeaders(change),
          },
          read: toAutomation,
        }),
      ),
    removeAutomation: (removal) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: automationPath(removal),
          ...commandHeaders(removal),
        },
        read: nothing,
      }),
    testAutomation: (test) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${automationPath(test)}/test-runs`,
          body: test.test,
          idempotencyKey: test.idempotencyKey,
        },
        read: toRunResult,
      }),
    listExecutions: (listing) =>
      call({
        client,
        request: { method: 'GET', path: executionsPath(listing) },
        read: toExecutionPage,
      }),
  };
}

function executionsPath(listing: AutomationExecutionListing): string {
  const query = new URLSearchParams();
  if (listing.cursor) {
    query.set('cursor', listing.cursor);
  }
  return withQuery({ path: `${automationPath(listing)}/executions`, query });
}
