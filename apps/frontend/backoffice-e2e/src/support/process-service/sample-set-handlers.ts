import type { ServiceAnswer } from '../service-types';
import { FIXED_TIME, type JsonObject } from './records';
import {
  bodyOf,
  expectRevision,
  type ProcessHandlers,
  type ProcessRequest,
  processOfPath,
  refuseConflict,
  textOf,
} from './request';
import type { StoredSampleSet } from './sample-sets';

const AUTHOR = 'Pessoa E2E';
const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;
const EXPIRES_AT = '2027-03-01T10:00:00.000Z';

function summaryOfSet(set: StoredSampleSet): JsonObject {
  return {
    sampleSetId: set.sampleSetId,
    name: set.name,
    author: AUTHOR,
    updatedAt: FIXED_TIME,
    expiresAt: EXPIRES_AT,
    revision: set.revision,
  };
}

function savedAnswer(set: StoredSampleSet, status: number): ServiceAnswer {
  return { status, body: summaryOfSet(set), etag: String(set.revision) };
}

function setOfPath(request: ProcessRequest): StoredSampleSet {
  const { id } = processOfPath(request);
  return request.world.sampleSets.get(id, request.params.sampleSetId);
}

/** O nome e o resto do pedido, recusando o nome que outro conjunto do processo já usa. */
function contentOf(request: ProcessRequest, ownId?: string) {
  const body = bodyOf(request);
  const name = textOf({ body, key: 'name' }) ?? '';
  const { id } = processOfPath(request);
  const taken = request.world.sampleSets
    .list(id)
    .some((set) => set.name === name && set.sampleSetId !== ownId);
  if (taken) {
    refuseConflict('sample_set_name_taken', 'Já existe um conjunto assim.');
  }
  const { name: _name, ...content } = body;
  return { name, content };
}

function listSets(request: ProcessRequest): ServiceAnswer {
  const { id } = processOfPath(request);
  const items = request.world.sampleSets.list(id).map(summaryOfSet);
  return { status: OK, body: { items } };
}

function readSet(request: ProcessRequest): ServiceAnswer {
  const set = setOfPath(request);
  return {
    status: OK,
    body: { ...summaryOfSet(set), ...set.content },
    etag: String(set.revision),
  };
}

function createSet(request: ProcessRequest): ServiceAnswer {
  const { id: processId } = processOfPath(request);
  const fields = contentOf(request);
  const set = request.world.sampleSets.add({ processId, ...fields });
  return savedAnswer(set, CREATED);
}

function replaceSet(request: ProcessRequest): ServiceAnswer {
  const current = setOfPath(request);
  expectRevision({ request, current: current.revision });
  const fields = contentOf(request, current.sampleSetId);
  return savedAnswer(request.world.sampleSets.replace(current, fields), OK);
}

function removeSet(request: ProcessRequest): ServiceAnswer {
  const current = setOfPath(request);
  expectRevision({ request, current: current.revision });
  request.world.sampleSets.remove(current);
  return { status: NO_CONTENT };
}

/** As rotas dos conjuntos de exemplo de um processo. */
export const SAMPLE_SET_HANDLERS: ProcessHandlers = {
  'get /processes/{processId}/sample-sets': listSets,
  'get /processes/{processId}/sample-sets/{sampleSetId}': readSet,
  'post /processes/{processId}/sample-sets': createSet,
  'put /processes/{processId}/sample-sets/{sampleSetId}': replaceSet,
  'delete /processes/{processId}/sample-sets/{sampleSetId}': removeSet,
};
