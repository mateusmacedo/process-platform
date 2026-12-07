import type { JsonObject } from './records';
import { BoardRefusal, type BoardWorld } from './world';

const PRECONDITION_FAILED = 412;
const BAD_REQUEST = 400;
const CONFLICT = 409;

/** O pedido ao `board` já casado com o contrato, como cada handler do fake o recebe. */
export interface BoardRequest {
  readonly world: BoardWorld;
  readonly params: Readonly<Record<string, string>>;
  readonly query: URLSearchParams;
  /** O corpo JSON lido, ou `undefined` sem corpo. */
  readonly body: unknown;
  /** A revisão de `If-Match`, ou `null` sem o cabeçalho. */
  readonly ifMatch: number | null;
}

export interface BinaryAnswer {
  readonly content: Buffer;
  readonly mediaType: string;
  readonly name: string;
}

/** A resposta do handler: status, corpo JSON e, nas escritas, a revisão nova que vai no `ETag`. */
export interface BoardAnswer {
  readonly status: number;
  readonly body?: unknown;
  readonly revision?: number;
  readonly binary?: BinaryAnswer;
}

export type BoardHandler = (request: BoardRequest) => BoardAnswer;

/** Os handlers pelo método e pelo caminho do contrato depois de `/v1/workspaces/{workspaceId}`. */
export type HandlerTable = Readonly<Record<string, BoardHandler>>;

/** Recusa a edição que leva uma revisão diferente da que o recurso tem agora, como o `board` faz. */
export function expectRevision(request: BoardRequest, current: number): void {
  if (request.ifMatch !== null && request.ifMatch !== current) {
    throw new BoardRefusal(
      PRECONDITION_FAILED,
      'precondition_failed',
      'O recurso mudou desde a leitura.',
    );
  }
}

export function refuseInput(message: string): never {
  throw new BoardRefusal(BAD_REQUEST, 'invalid_input', message);
}

export function refuseConflict(code: string, message: string): never {
  throw new BoardRefusal(CONFLICT, code, message);
}

export function bodyOf(request: BoardRequest): JsonObject {
  const { body } = request;
  if (typeof body !== 'object' || body === null || Array.isArray(body)) {
    refuseInput('O corpo precisa ser um objeto JSON.');
  }
  return body as JsonObject;
}

export function textOf(body: JsonObject, key: string): string | undefined {
  const value = body[key];
  return typeof value === 'string' ? value : undefined;
}

export function requiredText(body: JsonObject, key: string): string {
  const value = textOf(body, key);
  if (value === undefined || value.trim() === '') {
    refuseInput(`O campo ${key} é obrigatório.`);
  }
  return value;
}

export function workspaceOf(request: BoardRequest): string {
  return request.params.workspaceId;
}

let sequence = 0;

/** Um id novo, legível no traço do teste, como `column-3`. */
export function newId(prefix: string): string {
  sequence += 1;
  return `${prefix}-${Date.now().toString(36)}-${sequence}`;
}
