import { ServiceRefusal } from '../service-refusal';
import type { ServiceAnswer } from '../service-types';
import { operationsInUse } from './operations-in-use';
import type { IssueBody, StoredVersion } from './records';
import {
  expectRevisionId,
  type ProcessHandlers,
  type ProcessRequest,
  processOfPath,
  refuseConflict,
} from './request';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;
const UNPROCESSABLE = 422;

function versionSummary(version: StoredVersion): Record<string, unknown> {
  const { document: _document, ...summary } = version;
  return summary;
}

function versionOfPath(request: ProcessRequest): StoredVersion {
  const stored = processOfPath(request);
  const number = Number(request.params.number);
  const version = stored.versions.find((item) => item.number === number);
  if (version === undefined) {
    throw new ServiceRefusal({
      status: 404,
      code: 'not_found',
      message: `A versão ${request.params.number} não existe no processo.`,
    });
  }
  return version;
}

function errorsOf(issues: readonly IssueBody[]): readonly IssueBody[] {
  return issues.filter((issue) => issue.severity === 'error');
}

function refuseInvalidGraph(issues: readonly IssueBody[]): never {
  throw new ServiceRefusal({
    status: UNPROCESSABLE,
    code: 'invalid_graph',
    message: 'O desenho tem erros.',
    details: { issues },
  });
}

function listVersions(request: ProcessRequest): ServiceAnswer {
  const stored = processOfPath(request);
  return { status: OK, body: { items: stored.versions.map(versionSummary) } };
}

function readVersion(request: ProcessRequest): ServiceAnswer {
  const version = versionOfPath(request);
  const operations = operationsInUse(version.document);
  return { status: OK, body: { ...version, operations } };
}

/**
 * Publica a revisão corrente do rascunho: recusa quando o desenho tem erro (os que a validação do teste devolve ou os
 * de `rejectNextPublication`) ou quando a revisão já virou versão.
 */
function publishVersion(request: ProcessRequest): ServiceAnswer {
  const stored = processOfPath(request);
  const { world } = request;
  expectRevisionId({ request, current: stored.draft.revision.id });
  const rejected = world.takeRejection();
  const blocking =
    rejected ?? errorsOf(world.validate(stored.draft.document).issues);
  if (blocking.length > 0) {
    refuseInvalidGraph(blocking);
  }
  const published = stored.versions.some(
    (version) => version.sourceRevision === stored.draft.revision.id,
  );
  if (published) {
    refuseConflict(
      'revision_already_published',
      'Esta revisão do rascunho já foi publicada.',
    );
  }
  return { status: CREATED, body: versionSummary(world.publish(stored)) };
}

function deactivateVersion(request: ProcessRequest): ServiceAnswer {
  versionOfPath(request).active = false;
  return { status: NO_CONTENT };
}

/** As versões publicadas de um processo: lista, leitura, publicação do rascunho e saída de novos inícios. */
export const VERSION_HANDLERS: ProcessHandlers = {
  'get /processes/{processId}/versions': listVersions,
  'get /processes/{processId}/versions/{number}': readVersion,
  'post /processes/{processId}/versions': publishVersion,
  'post /processes/{processId}/versions/{number}/deactivation':
    deactivateVersion,
};
