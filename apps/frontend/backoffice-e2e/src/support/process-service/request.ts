import { ServiceRefusal } from '../service-refusal';
import type {
  ServiceHandler,
  ServiceHandlers,
  ServiceRequest,
} from '../service-types';
import { FIXED_TIME, type JsonObject, type StoredProcess } from './records';
import type { ProcessWorld } from './world';

const BAD_REQUEST = 400;
const CONFLICT = 409;
const PRECONDITION_FAILED = 412;
const PRECONDITION_REQUIRED = 428;

export type ProcessRequest = ServiceRequest<ProcessWorld>;
export type ProcessHandler = ServiceHandler<ProcessWorld>;
export type ProcessHandlers = ServiceHandlers<ProcessWorld>;

export function refuseInput(message: string): never {
  throw new ServiceRefusal({
    status: BAD_REQUEST,
    code: 'invalid_input',
    message,
  });
}

export function refuseConflict(code: string, message: string): never {
  throw new ServiceRefusal({ status: CONFLICT, code, message });
}

function refuseStale(): never {
  throw new ServiceRefusal({
    status: PRECONDITION_FAILED,
    code: 'precondition_failed',
    message: 'O recurso mudou desde a leitura.',
  });
}

function refuseWithoutPrecondition(): never {
  throw new ServiceRefusal({
    status: PRECONDITION_REQUIRED,
    code: 'precondition_required',
    message: 'A mudança precisa informar a revisão em If-Match.',
  });
}

/** Recusa a mudança sem `If-Match` (`428`) antes de ler o recurso, como a entrada das rotas de conexão do serviço. */
export function expectPrecondition(request: ProcessRequest): void {
  if (request.ifMatch === null) {
    refuseWithoutPrecondition();
  }
}

/** Recusa a mudança sem `If-Match` (`428`) ou com a revisão numerada que não é a corrente (`412`). */
export function expectRevision({
  request,
  current,
}: {
  readonly request: ProcessRequest;
  readonly current: number;
}): void {
  if (request.ifMatch === null) {
    refuseWithoutPrecondition();
  }
  if (request.ifMatch !== current) {
    refuseStale();
  }
}

/** Recusa a mudança sem `If-Match` (`428`) ou com o id de revisão que não é o corrente (`412`). */
export function expectRevisionId({
  request,
  current,
}: {
  readonly request: ProcessRequest;
  readonly current: string;
}): void {
  if (request.ifMatchText === null) {
    refuseWithoutPrecondition();
  }
  if (request.ifMatchText !== current) {
    refuseStale();
  }
}

/** O corpo JSON do pedido, que o contrato exige ser um objeto. */
export function bodyOf(request: ProcessRequest): JsonObject {
  const { body } = request;
  if (typeof body !== 'object' || body === null || Array.isArray(body)) {
    refuseInput('O corpo precisa ser um objeto JSON.');
  }
  return body as JsonObject;
}

export function textOf({
  body,
  key,
}: {
  readonly body: JsonObject;
  readonly key: string;
}): string | undefined {
  const value = body[key];
  return typeof value === 'string' ? value : undefined;
}

/** O campo que é um objeto JSON, ou a recusa `400` quando falta ou não é um objeto. */
export function documentOf(body: JsonObject): JsonObject {
  const value = body.document;
  if (typeof value !== 'object' || value === null || Array.isArray(value)) {
    refuseInput('O campo document é obrigatório.');
  }
  return value as JsonObject;
}

/** O processo do caminho (`{processId}`), ou `404 not_found`. */
export function processOfPath(request: ProcessRequest): StoredProcess {
  return request.world.get(request.params.processId);
}

/** O processo como a lista e as rotas de definição o devolvem. */
export function summaryOf(stored: StoredProcess): JsonObject {
  const { revision } = stored.draft;
  return {
    id: stored.id,
    name: stored.name,
    description: stored.description,
    archived: stored.archived,
    draftRevision: { id: revision.id, number: revision.number },
    lastVersion: stored.versions.at(-1)?.number ?? null,
    updatedAt: FIXED_TIME,
    revision: stored.revision,
  };
}
