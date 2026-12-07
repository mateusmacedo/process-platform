import { randomUUID } from 'node:crypto';
import { setTimeout as delay } from 'node:timers/promises';

import type { Page, Request, Route } from '@playwright/test';

import { BOARD_HANDLERS } from './board-handlers';
import { CARD_CONTENT_HANDLERS } from './card-content-handlers';
import { CARD_DETAIL_HANDLERS } from './card-detail-handlers';
import { CARD_HANDLERS } from './card-handlers';
import { CARD_LINK_HANDLERS } from './card-link-handlers';
import { COLUMN_HANDLERS } from './column-handlers';
import {
  type BoardContract,
  loadBoardContract,
  type MatchedOperation,
} from './contract';
import type { BoardAnswer, HandlerTable } from './handler';
import { BoardRefusal, type BoardWorld } from './world';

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

interface Delivery {
  readonly status: number;
  readonly headers: Record<string, string>;
  readonly body: string | Buffer;
}

function errorBody(code: string, message: string): string {
  return JSON.stringify({ error: { code, message, requestId: randomUUID() } });
}

function failure(status: number, code: string): Delivery {
  return {
    status,
    headers: { 'content-type': 'application/json' },
    body: errorBody(code, 'Falha simulada pelo e2e.'),
  };
}

function deliveryOf(answer: BoardAnswer): Delivery {
  if (answer.binary !== undefined) {
    const name = encodeURIComponent(answer.binary.name);
    return {
      status: answer.status,
      headers: {
        'content-type': answer.binary.mediaType,
        'content-disposition': `attachment; filename*=UTF-8''${name}`,
        'x-content-type-options': 'nosniff',
      },
      body: answer.binary.content,
    };
  }
  const headers: Record<string, string> = {};
  if (answer.revision !== undefined) {
    headers.etag = `"${answer.revision}"`;
  }
  if (answer.body === undefined) {
    return { status: answer.status, headers, body: '' };
  }
  headers['content-type'] = 'application/json';
  return { status: answer.status, headers, body: JSON.stringify(answer.body) };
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
  const contract = contractOnce();
  const violations: string[] = [];
  const receipts = new Map<string, Delivery>();

  function answer(operation: MatchedOperation, request: Request): Delivery {
    const handler = HANDLERS[handlerKey(operation)];
    if (handler === undefined) {
      violations.push(`sem handler no fake: ${handlerKey(operation)}`);
      return failure(500, 'internal_error');
    }
    const query = new URL(request.url()).searchParams;
    const body = bodyOf(request);
    const problems = contract.checkRequest({
      operation,
      headers: request.headers(),
      query,
      body,
    });
    for (const problem of problems) {
      violations.push(`pedido ${handlerKey(operation)}: ${problem}`);
    }
    let result: BoardAnswer;
    try {
      result = handler({
        world,
        params: operation.params,
        query,
        body,
        ifMatch: ifMatchOf(request),
      });
    } catch (error) {
      if (!(error instanceof BoardRefusal)) {
        throw error;
      }
      result = {
        status: error.status,
        body: JSON.parse(errorBody(error.code, error.message)),
      };
    }
    if (result.binary === undefined) {
      const answerProblems = contract.checkResponse({
        operation,
        status: result.status,
        body: result.body,
      });
      for (const problem of answerProblems) {
        violations.push(
          `resposta ${handlerKey(operation)} ${result.status}: ${problem}`,
        );
      }
    }
    return deliveryOf(result);
  }

  function deliver(route: Route): Delivery {
    const request = route.request();
    const scenario = request.headers()[SCENARIO_HEADER];
    if (scenario === 'error') {
      return failure(500, 'internal_error');
    }
    if (scenario === 'unavailable') {
      return failure(502, 'board_unavailable');
    }
    const path = new URL(request.url()).pathname.slice(BFF_PREFIX.length);
    const operation = contract.match(request.method(), path);
    if (operation === null) {
      violations.push(`fora do contrato: ${request.method()} ${path}`);
      return failure(404, 'not_found');
    }
    const key = request.headers()['idempotency-key'];
    const receiptKey = `${request.method()} ${path} ${key}`;
    const repeated =
      WRITE_METHODS.has(request.method()) && key !== undefined
        ? receipts.get(receiptKey)
        : undefined;
    if (repeated !== undefined) {
      return repeated;
    }
    const delivery = answer(operation, request);
    if (key !== undefined && delivery.status < 300) {
      receipts.set(receiptKey, delivery);
    }
    return delivery;
  }

  await page.route(isBoardCall, async (route) => {
    const delivery = deliver(route);
    const slow = route.request().headers()[SCENARIO_HEADER] === 'slow';
    if (slow && delivery.status < 300) {
      await delay(SLOW_ANSWER_MS);
    }
    await route.fulfill(delivery);
  });
  return { violations };
}
