import { ServiceRefusal } from '../service-refusal';
import type { ServiceAnswer } from '../service-types';
import type { JsonObject, StoredProcess } from './records';
import {
  bodyOf,
  documentOf,
  expectRevision,
  type ProcessHandlers,
  type ProcessRequest,
  processOfPath,
  refuseInput,
  summaryOf,
  textOf,
} from './request';

const OK = 200;
const CREATED = 201;
const CONFLICT = 409;
const EMPTY_DOCUMENT: JsonObject = { version: 2, lanes: [], graph: {} };

function refuseNameTaken(): never {
  throw new ServiceRefusal({
    status: CONFLICT,
    code: 'name_taken',
    message: 'Já existe um processo com esse nome neste espaço.',
  });
}

interface NameCheck {
  readonly request: ProcessRequest;
  readonly name: string;
  /** O processo que está sendo renomeado, que não conta como dono do nome. */
  readonly own?: StoredProcess;
}

function checkedName({ request, name, own }: NameCheck): string {
  const trimmed = name.trim();
  if (trimmed === '') {
    refuseInput('O campo name é obrigatório.');
  }
  const owner = request.world.nameTakenBy(trimmed);
  if (owner !== undefined && owner !== own) {
    refuseNameTaken();
  }
  return trimmed;
}

function listProcesses(request: ProcessRequest): ServiceAnswer {
  const archived = request.query.get('archived') === 'true';
  const items = request.world
    .all()
    .filter((stored) => stored.archived === archived)
    .map(summaryOf);
  return { status: OK, body: { items, nextCursor: null } };
}

function createProcess(request: ProcessRequest): ServiceAnswer {
  const body = bodyOf(request);
  const name = checkedName({
    request,
    name: textOf({ body, key: 'name' }) ?? '',
  });
  const stored = request.world.create({
    name,
    description: textOf({ body, key: 'description' }) ?? null,
    document: body.document === undefined ? EMPTY_DOCUMENT : documentOf(body),
  });
  return { status: CREATED, body: summaryOf(stored) };
}

function viewProcess(request: ProcessRequest): ServiceAnswer {
  const stored = processOfPath(request);
  return { status: OK, body: summaryOf(stored), revision: stored.revision };
}

function changeProcess(request: ProcessRequest): ServiceAnswer {
  const stored = processOfPath(request);
  expectRevision({ request, current: stored.revision });
  const body = bodyOf(request);
  const name = textOf({ body, key: 'name' });
  const description = textOf({ body, key: 'description' });
  if (name !== undefined) {
    stored.name = checkedName({ request, name, own: stored });
  }
  if (description !== undefined) {
    stored.description = description;
  }
  stored.revision += 1;
  return { status: OK, body: summaryOf(stored), revision: stored.revision };
}

function moveToArchive({
  request,
  archived,
}: {
  readonly request: ProcessRequest;
  readonly archived: boolean;
}): ServiceAnswer {
  const stored = processOfPath(request);
  expectRevision({ request, current: stored.revision });
  stored.archived = archived;
  stored.revision += 1;
  return { status: OK, body: summaryOf(stored), revision: stored.revision };
}

function duplicateProcess(request: ProcessRequest): ServiceAnswer {
  const source = processOfPath(request);
  const copy = request.world.create({
    name: request.world.copyName(source.name),
    description: source.description,
    document: source.draft.document,
  });
  return { status: CREATED, body: summaryOf(copy) };
}

/** Os processos do workspace: lista, criação, leitura, mudança de nome e descrição, arquivo e cópia. */
export const PROCESS_HANDLERS: ProcessHandlers = {
  'get /processes': listProcesses,
  'post /processes': createProcess,
  'get /processes/{processId}': viewProcess,
  'patch /processes/{processId}': changeProcess,
  'post /processes/{processId}/archive': (request) =>
    moveToArchive({ request, archived: true }),
  'post /processes/{processId}/restore': (request) =>
    moveToArchive({ request, archived: false }),
  'post /processes/{processId}/duplicates': duplicateProcess,
};
