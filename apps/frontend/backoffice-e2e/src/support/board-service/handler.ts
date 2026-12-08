import type { BoardRecord, CardRecord, JsonObject } from './records';
import { BoardRefusal, type RefusalReason } from './refusal';
import type { BoardWorld } from './world';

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

export interface RevisionCheck {
  readonly request: BoardRequest;
  /** A revisão que o recurso tem agora. */
  readonly current: number;
}

/** Recusa a edição que leva uma revisão diferente da que o recurso tem agora, como o `board` faz. */
export function expectRevision({ request, current }: RevisionCheck): void {
  if (request.ifMatch !== null && request.ifMatch !== current) {
    throw new BoardRefusal({
      status: PRECONDITION_FAILED,
      code: 'precondition_failed',
      message: 'O recurso mudou desde a leitura.',
    });
  }
}

export function refuseInput(message: string): never {
  throw new BoardRefusal({
    status: BAD_REQUEST,
    code: 'invalid_input',
    message,
  });
}

/** Recusa com `409`, como o `board` faz quando o estado não deixa o comando passar. */
export function refuseConflict({ code, message }: RefusalReason): never {
  throw new BoardRefusal({ status: CONFLICT, code, message });
}

/** O corpo JSON do pedido, com a leitura dos campos que o `board` recusa quando faltam. */
export class RequestBody {
  readonly json: JsonObject;

  constructor(json: JsonObject) {
    this.json = json;
  }

  text(key: string): string | undefined {
    const value = this.json[key];
    return typeof value === 'string' ? value : undefined;
  }

  requiredText(key: string): string {
    const value = this.text(key);
    if (value === undefined || value.trim() === '') {
      refuseInput(`O campo ${key} é obrigatório.`);
    }
    return value;
  }

  /** O campo que é um objeto JSON, ou `undefined` quando falta ou é `null` ou um valor simples. */
  object(key: string): JsonObject | undefined {
    const value = this.json[key];
    if (typeof value !== 'object' || value === null) {
      return undefined;
    }
    return value as JsonObject;
  }
}

export function bodyOf(request: BoardRequest): RequestBody {
  const { body } = request;
  if (typeof body !== 'object' || body === null || Array.isArray(body)) {
    refuseInput('O corpo precisa ser um objeto JSON.');
  }
  return new RequestBody(body as JsonObject);
}

export function workspaceOf(request: BoardRequest): string {
  return request.params.workspaceId;
}

/** O quadro do caminho (`{boardId}`), no workspace do pedido. */
export function boardOfPath(request: BoardRequest): BoardRecord {
  return request.world.board({
    workspaceId: workspaceOf(request),
    boardId: request.params.boardId,
  });
}

export interface CardLookup {
  readonly request: BoardRequest;
  readonly cardId: string;
}

/** Um card do workspace do pedido, como o pai, o bloqueador ou o card relacionado. */
export function cardInWorkspace({ request, cardId }: CardLookup): CardRecord {
  return request.world.card({ workspaceId: workspaceOf(request), cardId });
}

/** O card do caminho (`{cardId}`), só para leitura: sem conferir o `If-Match`. */
export function cardOfPath(request: BoardRequest): CardRecord {
  return cardInWorkspace({ request, cardId: request.params.cardId });
}

let sequence = 0;

/** Um id novo, legível no traço do teste, como `column-3`. */
export function newId(prefix: string): string {
  sequence += 1;
  return `${prefix}-${Date.now().toString(36)}-${sequence}`;
}
