import { notFound } from '../service-refusal';
import type { ServiceAnswer } from '../service-types';
import type { StoredProcess, StoredRevision } from './records';
import {
  bodyOf,
  documentOf,
  expectRevisionId,
  type ProcessHandlers,
  type ProcessRequest,
  processOfPath,
} from './request';

const OK = 200;
const PAGE_SIZE = 50;

function draftBody(stored: StoredProcess): unknown {
  return {
    revision: stored.draft.revision,
    document: stored.draft.document,
  };
}

function readDraft(request: ProcessRequest): ServiceAnswer {
  const stored = processOfPath(request);
  return {
    status: OK,
    body: draftBody(stored),
    etag: stored.draft.revision.id,
  };
}

function writeDraft(request: ProcessRequest): ServiceAnswer {
  const stored = processOfPath(request);
  expectRevisionId({ request, current: stored.draft.revision.id });
  const document = documentOf(bodyOf(request));
  request.world.saveDraft({ stored, document });
  return {
    status: OK,
    body: draftBody(stored),
    etag: stored.draft.revision.id,
  };
}

/** Da mais nova para a mais antiga; o cursor é o número da última revisão da página anterior. */
function listRevisions(request: ProcessRequest): ServiceAnswer {
  const stored = processOfPath(request);
  const limit = Number(request.query.get('limit') ?? PAGE_SIZE);
  const cursor = Number(request.query.get('cursor') ?? Number.MAX_SAFE_INTEGER);
  const older = stored.revisions
    .filter((revision) => revision.number < cursor)
    .reverse();
  const items = older.slice(0, limit);
  const last = items.at(-1);
  const nextCursor =
    older.length > limit && last !== undefined
      ? { nextCursor: String(last.number) }
      : {};
  return { status: OK, body: { items, ...nextCursor } };
}

function revisionOfPath(request: ProcessRequest): StoredRevision {
  const number = Number(request.params.number);
  const revision = processOfPath(request).revisions.find(
    (item) => item.number === number,
  );
  if (revision === undefined) {
    throw notFound(`A revisão ${number} não existe.`);
  }
  return revision;
}

function readRevision(request: ProcessRequest): ServiceAnswer {
  const revision = revisionOfPath(request);
  const document = request.world.documentOfRevision(revision);
  return { status: OK, body: { revision, document } };
}

/** Grava uma revisão nova com o desenho da antiga; nenhuma revisão é apagada. */
function restoreRevision(request: ProcessRequest): ServiceAnswer {
  const stored = processOfPath(request);
  const source = revisionOfPath(request);
  expectRevisionId({ request, current: stored.draft.revision.id });
  const document = request.world.documentOfRevision(source) ?? {};
  const restoredFrom = source.number;
  const revision = request.world.saveDraft({ stored, document, restoredFrom });
  return { status: OK, body: draftBody(stored), etag: revision.id };
}

/** O rascunho de um processo: leitura, gravação conferida pela revisão e o histórico de revisões. */
export const DRAFT_HANDLERS: ProcessHandlers = {
  'get /processes/{processId}/draft': readDraft,
  'put /processes/{processId}/draft': writeDraft,
  'get /processes/{processId}/draft/revisions': listRevisions,
  'get /processes/{processId}/draft/revisions/{number}': readRevision,
  'post /processes/{processId}/draft/revisions/{number}/restore':
    restoreRevision,
};
