import { ServiceRefusal } from '../service-refusal';
import type { ServiceAnswer } from '../service-types';
import { readJsonFile } from './files';
import type { JsonObject, StoredProcess } from './records';
import {
  bodyOf,
  documentOf,
  type ProcessHandlers,
  type ProcessRequest,
  processOfPath,
  refuseInput,
} from './request';
import { revisionDiff } from './revision-diff';

const OK = 200;
const DRAFT_SIDE = 'draft';
const NOT_FOUND = 404;

/**
 * NOTE: o catálogo de nós do serviço, com as entradas e saídas de cada tipo. Como o serviço, devolve `inputLimit: null`
 * quando a entrada não tem limite, e o painel o lê como `many`.
 */
const NODE_TYPES = readJsonFile('node-types.json');

function nodeTypes(): ServiceAnswer {
  return { status: OK, body: NODE_TYPES };
}

function validateDocument(request: ProcessRequest): ServiceAnswer {
  processOfPath(request);
  const document = documentOf(bodyOf(request));
  return { status: OK, body: request.world.validate(document) };
}

function simulateProcess(request: ProcessRequest): ServiceAnswer {
  processOfPath(request);
  const body = bodyOf(request);
  const { input, answers, start } = body;
  const optional = (value: unknown): JsonObject | undefined =>
    typeof value === 'object' && value !== null
      ? (value as JsonObject)
      : undefined;
  const result = request.world.simulate({
    document: documentOf(body),
    input: optional(input),
    answers: optional(answers),
    start: optional(start),
  });
  return { status: OK, body: result };
}

function documentOfSide({
  stored,
  side,
}: {
  readonly stored: StoredProcess;
  readonly side: string | null;
}): JsonObject {
  if (side === null || side === '') {
    refuseInput('Os parâmetros from e to são obrigatórios.');
  }
  if (side === DRAFT_SIDE) {
    return stored.draft.document;
  }
  const version = stored.versions.find((item) => String(item.number) === side);
  if (version === undefined) {
    throw new ServiceRefusal({
      status: NOT_FOUND,
      code: 'not_found',
      message: `O lado ${side} não existe no processo.`,
    });
  }
  return version.document;
}

function compareRevisions(request: ProcessRequest): ServiceAnswer {
  const stored = processOfPath(request);
  const from = request.query.get('from');
  const to = request.query.get('to');
  const diff = revisionDiff({
    from: documentOfSide({ stored, side: from }),
    to: documentOfSide({ stored, side: to }),
  });
  return { status: OK, body: { from, to, ...diff } };
}

/** O que o serviço calcula sobre um desenho: catálogo de nós, validação, simulação e comparação de revisões. */
export const ANALYSIS_HANDLERS: ProcessHandlers = {
  'get /node-types': nodeTypes,
  'post /processes/{processId}/validations': validateDocument,
  'post /processes/{processId}/simulations': simulateProcess,
  'get /processes/{processId}/comparisons': compareRevisions,
};
