import { setTimeout as delay } from 'node:timers/promises';

import type { Page, Request, Route } from '@playwright/test';

import type { MatchedOperation, OpenApiContract } from './openapi-contract';
import { isPanelApiCall, type PanelCall } from './panel-api-routes';
import {
  type Delivery,
  deliveryOf,
  errorBody,
  failure,
} from './service-delivery';
import { ServiceRefusal } from './service-refusal';
import type {
  ServiceAnswer,
  ServiceHandler,
  ServiceHandlers,
} from './service-types';

const BFF_PREFIX = '/panel-api';
const WORKSPACE_TEMPLATE = '/v1/workspaces/{workspaceId}';
const SCENARIO_HEADER = 'x-mock-scenario';
const SLOW_ANSWER_MS = 1500;
const WRITE_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);
const FORBIDDEN = 403;
const ERROR_STATUS = 400;
const CONFLICT = 409;
const ETAG_QUOTES = /^(W\/)?"|"$/g;

function ifMatchTextOf(request: Request): string | null {
  const header = request.headers()['if-match'];
  return header === undefined ? null : header.replace(ETAG_QUOTES, '');
}

function ifMatchOf(request: Request): number | null {
  const text = ifMatchTextOf(request);
  if (text === null) {
    return null;
  }
  const revision = Number(text);
  return Number.isInteger(revision) ? revision : -1;
}

function bodyOf(request: Request): unknown {
  const text = request.postData();
  if (text === null || text === '') {
    return undefined;
  }
  return JSON.parse(text);
}

/** NOTE: o `access` não tem o prefixo `/v1/workspaces/{workspaceId}`; o caminho do contrato dele é a chave inteira. */
function handlerKey(operation: MatchedOperation): string {
  const { method, template } = operation;
  if (!template.startsWith(WORKSPACE_TEMPLATE)) {
    return `${method} ${template}`;
  }
  return `${method} ${template.slice(WORKSPACE_TEMPLATE.length)}`;
}

/** A resposta guardada de uma chave e o pedido que a gerou. */
interface Receipt {
  readonly asked: string;
  readonly delivery: Delivery;
}

/** O que distingue dois pedidos com a mesma chave: o corpo e a revisão. */
function askedOf(request: Request): string {
  return `${ifMatchTextOf(request)} ${request.postData()}`;
}

/** Um serviço simulado numa página: o contrato, o estado e o que a conferência achou no caminho. */
interface ServiceState<World> {
  readonly contract: OpenApiContract;
  readonly world: World;
  readonly handlers: ServiceHandlers<World>;
  /** Os desvios do contrato achados até agora. */
  readonly violations: string[];
  /** A primeira resposta de cada `Idempotency-Key`, que a repetição devolve. */
  readonly receipts: Map<string, Receipt>;
  readonly refusesReusedKey: boolean;
  readonly admits: (workspaceId: string) => boolean;
  /** O prefixo do endereço do painel que o BFF tira antes de chegar ao serviço. */
  readonly prefix: string;
  readonly undeclaredErrorSchema?: string;
}

interface Call<World> {
  readonly state: ServiceState<World>;
  readonly operation: MatchedOperation;
  readonly request: Request;
}

interface HandlerRun<World> extends Call<World> {
  readonly handler: ServiceHandler<World>;
  readonly query: URLSearchParams;
  readonly body: unknown;
}

/** A resposta do handler, ou a recusa do serviço no corpo de erro do contrato. */
function runHandler<World>({
  state,
  request,
  operation,
  handler,
  query,
  body,
}: HandlerRun<World>): ServiceAnswer {
  try {
    return handler({
      world: state.world,
      params: operation.params,
      query,
      body,
      ifMatch: ifMatchOf(request),
      ifMatchText: ifMatchTextOf(request),
      idempotencyKey: request.headers()['idempotency-key'] ?? null,
    });
  } catch (error) {
    if (!(error instanceof ServiceRefusal)) {
      throw error;
    }
    const refusal = errorBody({
      code: error.code,
      message: error.message,
      details: error.details,
    });
    return { status: error.status, body: JSON.parse(refusal) };
  }
}

/** A recusa do serviço a quem não participa do workspace do caminho, como a porta `Grants` a dá. */
function notParticipating(): ServiceAnswer {
  const refusal = errorBody({
    code: 'forbidden',
    message: 'Você não participa deste espaço de trabalho.',
  });
  return { status: FORBIDDEN, body: JSON.parse(refusal) };
}

interface AdmissionCheck<World> {
  readonly state: ServiceState<World>;
  readonly operation: MatchedOperation;
}

function isAdmitted<World>({
  state,
  operation,
}: AdmissionCheck<World>): boolean {
  const { workspaceId } = operation.params;
  return workspaceId === undefined || state.admits(workspaceId);
}

interface AnswerCheck<World> {
  readonly state: ServiceState<World>;
  readonly operation: MatchedOperation;
  readonly result: ServiceAnswer;
}

/** Confere o corpo JSON da resposta no contrato; o download de um anexo não tem corpo JSON. */
function checkAnswer<World>({
  state,
  operation,
  result,
}: AnswerCheck<World>): void {
  if (result.binary !== undefined) {
    return;
  }
  const isError = result.status >= ERROR_STATUS;
  const problems = state.contract.checkResponse({
    operation,
    status: result.status,
    body: result.body,
    undeclaredBodySchema: isError ? state.undeclaredErrorSchema : undefined,
  });
  for (const problem of problems) {
    state.violations.push(
      `resposta ${handlerKey(operation)} ${result.status}: ${problem}`,
    );
  }
}

/** Confere o pedido no contrato, roda o handler da operação e confere a resposta. */
function answer<World>({ state, operation, request }: Call<World>): Delivery {
  const key = handlerKey(operation);
  const handler = state.handlers[key];
  if (handler === undefined) {
    state.violations.push(`sem handler no fake: ${key}`);
    return failure({ status: 500, code: 'internal_error' });
  }
  const query = new URL(request.url()).searchParams;
  const body = bodyOf(request);
  const problems = state.contract.checkRequest({
    operation,
    headers: request.headers(),
    query,
    body,
  });
  for (const problem of problems) {
    state.violations.push(`pedido ${key}: ${problem}`);
  }
  const result = isAdmitted({ state, operation })
    ? runHandler({ state, operation, request, handler, query, body })
    : notParticipating();
  checkAnswer({ state, operation, result });
  return deliveryOf(result);
}

interface PathCall<World> extends Call<World> {
  /** O caminho sem o prefixo do BFF. */
  readonly path: string;
}

/** A escrita repetida com a mesma `Idempotency-Key` devolve a primeira resposta guardada, sem rodar o comando de novo. */
function answerOnce<World>({
  state,
  operation,
  request,
  path,
}: PathCall<World>): Delivery {
  const key = request.headers()['idempotency-key'];
  const receiptKey = `${request.method()} ${path} ${key}`;
  const repeated =
    WRITE_METHODS.has(request.method()) && key !== undefined
      ? state.receipts.get(receiptKey)
      : undefined;
  if (repeated !== undefined) {
    if (state.refusesReusedKey && repeated.asked !== askedOf(request)) {
      return failure({ status: CONFLICT, code: 'idempotency_key_reused' });
    }
    return repeated.delivery;
  }
  const delivery = answer({ state, operation, request });
  if (key !== undefined && delivery.status < 300 && !delivery.releasesKey) {
    state.receipts.set(receiptKey, { asked: askedOf(request), delivery });
  }
  return delivery;
}

interface RouteCall<World> {
  readonly state: ServiceState<World>;
  readonly route: Route;
  readonly unavailableCode: string;
}

/** A falha simulada do cenário do teste, ou a resposta da operação do contrato. */
function deliver<World>({
  state,
  route,
  unavailableCode,
}: RouteCall<World>): Delivery {
  const request = route.request();
  const scenario = request.headers()[SCENARIO_HEADER];
  if (scenario === 'error') {
    return failure({ status: 500, code: 'internal_error' });
  }
  if (scenario === 'unavailable') {
    return failure({ status: 502, code: unavailableCode });
  }
  const path = new URL(request.url()).pathname.slice(state.prefix.length);
  const operation = state.contract.match({ method: request.method(), path });
  if (operation === null) {
    state.violations.push(`fora do contrato: ${request.method()} ${path}`);
    return failure({ status: 404, code: 'not_found' });
  }
  return answerOnce({ state, operation, request, path });
}

export interface ServiceFakeParams<World> {
  readonly page: Page;
  readonly world: World;
  readonly contract: OpenApiContract;
  readonly handlers: ServiceHandlers<World>;
  /** As chamadas do painel que são deste serviço, pelo endereço e pelo método, como o BFF as divide. */
  readonly owns: (call: PanelCall) => boolean;
  /** O `code` da falha que o BFF devolve quando o serviço não responde (cenário `unavailable`). */
  readonly unavailableCode: string;
  /**
   * Se a pessoa logada participa do workspace do caminho; quem não participa recebe `403 forbidden`, conferido no
   * contrato, sem o handler rodar. Sem ele, todos participam.
   */
  readonly admits?: (workspaceId: string) => boolean;
  /** O prefixo do endereço do painel que o BFF tira antes de chegar ao serviço; o padrão é `/panel-api`. */
  readonly prefix?: string;
  /** Quais endereços da página este fake escuta; o padrão é a API do painel (`/panel-api/*`). */
  readonly listensTo?: (url: URL) => boolean;
  /** O efeito fora do corpo que a resposta tem no navegador, como o cookie de sessão, feito antes de entregá-la. */
  readonly settle?: () => Promise<void>;
  /**
   * O schema nomeado do contrato que vale para o corpo de erro de um status que o contrato declara sem corpo JSON
   * (`content: {}`); sem ele, esse corpo é desvio.
   */
  readonly undeclaredErrorSchema?: string;
  /** A mesma `Idempotency-Key` com outro corpo ou outra revisão recebe `409 idempotency_key_reused`. */
  readonly refusesReusedKey?: boolean;
}

/** Um serviço simulado na página: os desvios do contrato achados no caminho. */
export interface ServiceFake {
  /** Pedidos e respostas que não batem com o OpenAPI do serviço; o teste falha se sobrar algum. */
  readonly violations: readonly string[];
}

/**
 * WHY: o e2e não sobe o BFF nem os serviços, e o CI não tem Floci; este fake responde no navegador às rotas do serviço
 * que o BFF repassa, como o BFF: só as operações do contrato (fora dele, `404 not_found`), `If-Match`, `ETag`,
 * `Idempotency-Key` (a repetição devolve a primeira resposta) e o status e o corpo do serviço sem mudança. Cada pedido
 * e cada resposta passam pelo OpenAPI do serviço. A chamada de outro serviço segue, pelo `fallback`, para o fake dele.
 */
export async function installServiceFake<World>({
  page,
  world,
  contract,
  handlers,
  owns,
  unavailableCode,
  admits = () => true,
  prefix = BFF_PREFIX,
  listensTo = isPanelApiCall,
  undeclaredErrorSchema,
  settle,
  refusesReusedKey = false,
}: ServiceFakeParams<World>): Promise<ServiceFake> {
  const state: ServiceState<World> = {
    contract,
    world,
    handlers,
    violations: [],
    receipts: new Map(),
    refusesReusedKey,
    admits,
    prefix,
    undeclaredErrorSchema,
  };
  await page.route(listensTo, async (route) => {
    const request = route.request();
    const call = { url: new URL(request.url()), method: request.method() };
    if (!owns(call)) {
      await route.fallback();
      return;
    }
    const delivery = deliver({ state, route, unavailableCode });
    const slow = route.request().headers()[SCENARIO_HEADER] === 'slow';
    if (slow && delivery.status < 300) {
      await delay(SLOW_ANSWER_MS);
    }
    await settle?.();
    await route.fulfill(delivery);
  });
  return { violations: state.violations };
}
