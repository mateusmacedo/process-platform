import type { ServiceAnswer } from '../service-types';
import type { StoredProcess } from './records';
import {
  bodyOf,
  documentOf,
  expectRevisionId,
  type ProcessHandlers,
  type ProcessRequest,
  processOfPath,
} from './request';

const OK = 200;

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

function listRevisions(request: ProcessRequest): ServiceAnswer {
  const stored = processOfPath(request);
  return { status: OK, body: { items: stored.revisions } };
}

/** O rascunho de um processo: leitura, gravação conferida pela revisão e o histórico de revisões. */
export const DRAFT_HANDLERS: ProcessHandlers = {
  'get /processes/{processId}/draft': readDraft,
  'put /processes/{processId}/draft': writeDraft,
  'get /processes/{processId}/draft/revisions': listRevisions,
};
