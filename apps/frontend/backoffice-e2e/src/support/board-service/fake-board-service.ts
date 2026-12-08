import { setTimeout as delay } from 'node:timers/promises';

import type { Page, Request, Route } from '@playwright/test';

import { BOARD_HANDLERS } from './board-handlers';
import { CARD_CONTENT_HANDLERS } from './card-content-handlers';
import { CARD_DETAIL_HANDLERS } from './card-detail-handlers';
import { CARD_HANDLERS } from './card-handlers';
import { CARD_LINK_HANDLERS } from './card-link-handlers';
import { CARD_TREE_HANDLERS } from './card-tree-handlers';
import { COLUMN_HANDLERS } from './column-handlers';
import {
  type BoardContract,
  loadBoardContract,
  type MatchedOperation,
} from './contract';
import { type Delivery, deliveryOf, errorBody, failure } from './delivery';
import type { BoardAnswer, BoardHandler, HandlerTable } from './handler';
import { BoardRefusal } from './refusal';
import type { BoardWorld } from './world';

const BFF_PREFIX = '/panel-api';
const BOARD_PREFIX = `${BFF_PREFIX}/v1/workspaces/`;
const WORKSPACE_TEMPLATE = '/v1/workspaces/{workspaceId}';
const SCENARIO_HEADER = 'x-mock-scenario';
const SLOW_ANSWER_MS = 1500;
const WRITE_METHODS = new Set(['POST', 'PUT', 'PATCH', 'DELETE']);
const ETAG_QUOTES = /^(W\/)?"|"$/g;

const HANDLERS: HandlerTable = {
  ...BOARD_HANDLERS,
  ...COLUMN_HANDLERS,
  ...CARD_HANDLERS,
  ...CARD_DETAIL_HANDLERS,
  ...CARD_TREE_HANDLERS,
  ...CARD_LINK_HANDLERS,
  ...CARD_CONTENT_HANDLERS,
};

let sharedContract: BoardContract | null = null;

function contractOnce(): BoardContract {
  if (sharedContract === null) {
    sharedContract = loadBoardContract();
  }
  return sharedContract;
}

/** As chamadas do painel ao `board`, pelo BFF na própria origem (`/panel-api/v1/workspaces/...`). */
export function isBoardCall(url: URL): boolean {
  return url.pathname.startsWith(BOARD_PREFIX);
}

function ifMatchOf(request: Request): number | null {
  const header = request.headers()['if-match'];
  if (header === undefined) {
    return null;
  }
  const revision = Number(header.replace(ETAG_QUOTES, ''));
  return Number.isInteger(revision) ? revision : -1;
}

function bodyOf(request: Request): unknown {
  const text = request.postData();
  if (text === null || text === '') {
    return undefined;
  }
  return JSON.parse(text);
}

function handlerKey(operation: MatchedOperation): string {
  return `${operation.method} ${operation.template.slice(WORKSPACE_TEMPLATE.length)}`;
}

/** O `board` simulado numa página: o contrato, o estado e o que a conferência achou no caminho. */
interface ServiceState {
  readonly contract: BoardContract;
  readonly world: BoardWorld;
  /** Os desvios do contrato achados até agora. */
  readonly violations: string[];
  /** A primeira resposta de cada `Idempotency-Key`, que a repetição devolve. */
  readonly receipts: Map<string, Delivery>;
}

interface Call {
  readonly state: ServiceState;
  readonly operation: MatchedOperation;
  readonly request: Request;
}

interface HandlerRun extends Call {
  readonly handler: BoardHandler;
  readonly query: URLSearchParams;
  readonly body: unknown;
}

/** A resposta do handler, ou a recusa do `board` no corpo de erro do contrato. */
function runHandler({
  state,
  operation,
  request,
  handler,
  query,
  body,
}: HandlerRun): BoardAnswer {
  try {
    return handler({
      world: state.world,
      params: operation.params,
      query,
      body,
      ifMatch: ifMatchOf(request),
    });
  } catch (error) {
    if (!(error instanceof BoardRefusal)) {
      throw error;
    }
    const refusal = errorBody({ code: error.code, message: error.message });
    return { status: error.status, body: JSON.parse(refusal) };
  }
}

interface AnswerCheck {
  readonly state: ServiceState;
  readonly operation: MatchedOperation;
  readonly result: BoardAnswer;
}

/** Confere o corpo JSON da resposta no contrato; o download de um anexo não tem corpo JSON. */
function checkAnswer({ state, operation, result }: AnswerCheck): void {
  if (result.binary !== undefined) {
    return;
  }
  const problems = state.contract.checkResponse({
    operation,
    status: result.status,
    body: result.body,
  });
  for (const problem of problems) {
    state.violations.push(
      `resposta ${handlerKey(operation)} ${result.status}: ${problem}`,
    );
  }
}

/** Confere o pedido no contrato, roda o handler da operação e confere a resposta. */
function answer({ state, operation, request }: Call): Delivery {
  const key = handlerKey(operation);
  const handler = HANDLERS[key];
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
  const result = runHandler({
    state,
    operation,
    request,
    handler,
    query,
    body,
  });
  checkAnswer({ state, operation, result });
  return deliveryOf(result);
}

interface PathCall extends Call {
  /** O caminho sem o prefixo do BFF. */
  readonly path: string;
}

/** A escrita repetida com a mesma `Idempotency-Key` devolve a primeira resposta, sem rodar o comando de novo. */
function answerOnce({ state, operation, request, path }: PathCall): Delivery {
  const key = request.headers()['idempotency-key'];
  const receiptKey = `${request.method()} ${path} ${key}`;
  const repeated =
    WRITE_METHODS.has(request.method()) && key !== undefined
      ? state.receipts.get(receiptKey)
      : undefined;
  if (repeated !== undefined) {
    return repeated;
  }
  const delivery = answer({ state, operation, request });
  if (key !== undefined && delivery.status < 300) {
    state.receipts.set(receiptKey, delivery);
  }
  return delivery;
}

interface RouteCall {
  readonly state: ServiceState;
  readonly route: Route;
}

/** A falha simulada do cenário do teste, ou a resposta da operação do contrato. */
function deliver({ state, route }: RouteCall): Delivery {
  const request = route.request();
  const scenario = request.headers()[SCENARIO_HEADER];
  if (scenario === 'error') {
    return failure({ status: 500, code: 'internal_error' });
  }
  if (scenario === 'unavailable') {
    return failure({ status: 502, code: 'board_unavailable' });
  }
  const path = new URL(request.url()).pathname.slice(BFF_PREFIX.length);
  const operation = state.contract.match({ method: request.method(), path });
  if (operation === null) {
    state.violations.push(`fora do contrato: ${request.method()} ${path}`);
    return failure({ status: 404, code: 'not_found' });
  }
  return answerOnce({ state, operation, request, path });
}

export interface BoardServiceParams {
  readonly page: Page;
  readonly world: BoardWorld;
}

/** O `board` simulado na página: o que o painel pede ao serviço pelo BFF e os desvios do contrato achados no caminho. */
export interface BoardService {
  /** Pedidos e respostas que não batem com o OpenAPI do `board`; o teste falha se sobrar algum. */
  readonly violations: readonly string[];
}

/**
 * WHY: o e2e não sobe o BFF nem o `board`, e o CI não tem Floci; este fake responde no navegador às rotas do `board`
 * que o BFF repassa, como o BFF: só as operações do contrato (fora dele, `404 not_found`), `If-Match`, `ETag`,
 * `Idempotency-Key` (a repetição devolve a primeira resposta) e o status e o corpo do serviço sem mudança. Cada pedido
 * e cada resposta passam pelo OpenAPI do serviço.
 */
export async function installBoardService({
  page,
  world,
}: BoardServiceParams): Promise<BoardService> {
  const state: ServiceState = {
    contract: contractOnce(),
    world,
    violations: [],
    receipts: new Map(),
  };
  await page.route(isBoardCall, async (route) => {
    const delivery = deliver({ state, route });
    const slow = route.request().headers()[SCENARIO_HEADER] === 'slow';
    if (slow && delivery.status < 300) {
      await delay(SLOW_ANSWER_MS);
    }
    await route.fulfill(delivery);
  });
  return { violations: state.violations };
}
