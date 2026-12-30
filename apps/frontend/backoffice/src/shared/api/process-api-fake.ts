import type { ActivityType } from './activity-type-contract';
import { type ApiFailure, failed, succeeded } from './api-result';
import type {
  ContractReading,
  ContractReadingRequest,
} from './contract-reading-contract';
import type { ProcessApi } from './process-api';
import type {
  NodeType,
  OperationInUse,
  ProcessDocumentPayload,
  ProcessDraft,
  ProcessSummary,
  RevisionComparison,
  ValidationIssue,
  ValidationResult,
  VersionSummary,
} from './process-contract';
import type { SimulationRun } from './process-params';
import type { SimulationResult } from './process-simulation-contract';
import type { SchemaConversion } from './schema-conversion-contract';

export const FAKE_PROCESS_TIME = '2026-12-01T10:00:00.000Z';
const FAKE_AUTHOR = 'Ana';

import { fakeSampleSets } from './sample-set-fake';
/** Desenho mínimo com que um processo do falso nasce, quando o teste não dá o dele. */
export const FAKE_DOCUMENT: ProcessDocumentPayload = { version: 2, graph: {} };

export interface FakeVersionSeed {
  readonly document?: ProcessDocumentPayload;
  readonly active?: boolean;
  /** As operações que valem nos blocos dela; por padrão, nenhuma. */
  readonly operations?: readonly OperationInUse[];
}

export interface FakeProcessSeed {
  readonly id?: string;
  readonly name: string;
  readonly description?: string;
  readonly archived?: boolean;
  readonly document?: ProcessDocumentPayload;
  /** As versões publicadas, da primeira para a última. */
  readonly versions?: readonly FakeVersionSeed[];
}

interface StoredVersion {
  summary: VersionSummary;
  readonly document: ProcessDocumentPayload;
  readonly operations: readonly OperationInUse[];
}

interface StoredProcess {
  id: string;
  name: string;
  description: string | null;
  archived: boolean;
  revision: number;
  draft: ProcessDraft;
  versions: StoredVersion[];
}

type Operation = keyof ProcessApi;

/** O que a validação responde para o desenho em edição. */
export type ValidationAnswer = (
  document: ProcessDocumentPayload,
) => ValidationResult;

/** O que a comparação responde para os dois lados pedidos. */
export type ComparisonAnswer = (sides: {
  readonly from: string;
  readonly to: string;
}) => RevisionComparison;

/** O que a simulação responde para o desenho, os dados de exemplo e as respostas pedidos. */
export type SimulationResponder = (run: SimulationRun) => SimulationResult;

/** O que a conversão responde para o texto de um arquivo JSON Schema. */
export type ConversionAnswer = (schema: string) => SchemaConversion;

/** O que a leitura de um contrato responde. */
export type ContractAnswer = (
  reading: ContractReadingRequest,
) => ContractReading;

const NO_ISSUES: ValidationResult = { issues: [], levels: [] };

/** O que a conversão responde quando o teste não dá a resposta dela. */
const EMPTY_READING: ContractReading = {
  source: { format: 'openapi', title: 'Contrato', version: null },
  operations: [],
  declarations: null,
  notices: [],
};

const EMPTY_CONVERSION: SchemaConversion = {
  structure: { type: 'object', properties: {} },
  collection: false,
  description: null,
  omissions: [],
};

/** O que a simulação responde quando o teste não dá a resposta dele: o desenho não começa, sem motivo. */
const NOT_STARTED: SimulationResult = {
  status: 'not-started',
  outcome: null,
  applied: 0,
  trail: [],
  open: [],
  states: new Map(),
  takenExits: new Set(),
  issues: [],
  correlations: [],
};

export interface FakeProcessApi extends ProcessApi {
  /** Os processos como o serviço os devolve, na ordem de criação. */
  readonly summaries: () => readonly ProcessSummary[];
  readonly draftOf: (processId: string) => ProcessDraft | undefined;
  readonly versionsOf: (processId: string) => readonly VersionSummary[];
  /** As operações chamadas, na ordem, cada uma como `operação` ou `operação:id`. */
  readonly calls: string[];
  /** A próxima chamada da operação falha com `failure`; as seguintes voltam ao normal. */
  readonly failNext: (operation: Operation, failure: ApiFailure) => void;
  /** Tira o processo do serviço, como se ele tivesse sido removido. */
  readonly drop: (processId: string) => void;
  /** A partir daqui, a validação responde com o que `answer` calcular; por padrão, nenhum problema. */
  readonly respondValidation: (answer: ValidationAnswer) => void;
  /** A partir daqui, a comparação responde com o que `answer` calcular; por padrão, nenhuma diferença. */
  readonly respondComparison: (answer: ComparisonAnswer) => void;
  /** A partir daqui, a simulação responde com o que `answer` calcular; por padrão, o desenho não começa. */
  readonly respondSimulation: (answer: SimulationResponder) => void;
  /** A partir daqui, a conversão responde com o que `answer` calcular do texto; por padrão, uma estrutura vazia. */
  readonly respondConversion: (answer: ConversionAnswer) => void;
  readonly respondContract: (answer: ContractAnswer) => void;
  /** A próxima publicação é recusada com `422 invalid_graph` e estes problemas; as seguintes voltam ao normal. */
  readonly rejectNextPublication: (issues: readonly ValidationIssue[]) => void;
  /** O catálogo de nós que o serviço passa a devolver; por padrão, vazio. */
  readonly setNodeTypes: (types: readonly NodeType[]) => void;
  /** O catálogo de atividades que o serviço passa a devolver; por padrão, vazio. */
  readonly setActivityTypes: (types: readonly ActivityType[]) => void;
  /** Muda o rascunho como se outra pessoa o tivesse gravado, e devolve a revisão nova. */
  readonly writeElsewhere: (
    processId: string,
    document: ProcessDocumentPayload,
  ) => ProcessDraft;
}

export function refusal(status: number, code: string): ApiFailure {
  const kinds: Readonly<Record<number, ApiFailure['error']['kind']>> = {
    400: 'invalid',
    404: 'not-found',
    412: 'conflict',
    428: 'invalid',
  };
  return failed({
    kind: kinds[status] ?? 'invalid',
    status,
    problem: { type: code, title: code, status },
  });
}

function sameName(left: string, right: string): boolean {
  return left.trim().toLowerCase() === right.trim().toLowerCase();
}

function summaryOf(stored: StoredProcess): ProcessSummary {
  return {
    id: stored.id,
    name: stored.name,
    description: stored.description,
    archived: stored.archived,
    draftRevision: {
      id: stored.draft.revision.id,
      number: stored.draft.revision.number,
    },
    lastVersion: stored.versions.at(-1)?.summary.number ?? null,
    updatedAt: FAKE_PROCESS_TIME,
    revision: stored.revision,
  };
}

function revisionOf(
  number: number,
  document: ProcessDocumentPayload,
): ProcessDraft {
  const revision = {
    id: `r-${number}`,
    number,
    author: FAKE_AUTHOR,
    at: FAKE_PROCESS_TIME,
  };
  return { revision, document };
}

function seeded(seed: FakeProcessSeed, index: number): StoredProcess {
  const document = seed.document ?? FAKE_DOCUMENT;
  const versions = (seed.versions ?? []).map((version, position) => ({
    summary: {
      number: position + 1,
      hash: `hash-${position + 1}`,
      sourceRevision: `r-${position + 1}`,
      author: FAKE_AUTHOR,
      at: FAKE_PROCESS_TIME,
      active: version.active ?? true,
    },
    document: version.document ?? document,
    operations: version.operations ?? [],
  }));
  const draftNumber = Math.max(1, versions.length);
  return {
    id: seed.id ?? `p-${index + 1}`,
    name: seed.name,
    description: seed.description ?? null,
    archived: seed.archived ?? false,
    revision: 1,
    draft: revisionOf(draftNumber, document),
    versions,
  };
}

/** O serviço `process` simulado em memória, com as regras que o painel deixou de ter: nome único, revisões e versões. */
export function fakeProcessApi(
  seeds: readonly FakeProcessSeed[] = [],
): FakeProcessApi {
  const store: StoredProcess[] = seeds.map((seed, index) =>
    seeded(seed, index),
  );
  const failures = new Map<Operation, ApiFailure>();
  const calls: string[] = [];
  let created = seeds.length;
  let validation: ValidationAnswer = () => NO_ISSUES;
  let comparison: ComparisonAnswer = ({ from, to }) => ({
    from,
    to,
    nodes: { added: [], removed: [], changed: [] },
    edges: { added: [], removed: [], changed: [] },
  });
  let simulation: SimulationResponder = () => NOT_STARTED;
  let conversion: ConversionAnswer = () => EMPTY_CONVERSION;
  let contractReading: ContractAnswer = () => EMPTY_READING;
  let rejection: readonly ValidationIssue[] | null = null;
  let nodeTypes: readonly NodeType[] = [];
  let activityTypes: readonly ActivityType[] = [];

  function begin(operation: Operation, id?: string): ApiFailure | undefined {
    calls.push(id === undefined ? operation : `${operation}:${id}`);
    const failure = failures.get(operation);
    failures.delete(operation);
    return failure;
  }

  function find(id: string): StoredProcess | undefined {
    return store.find((item) => item.id === id);
  }

  function nameRefusal(name: string, ownId?: string): ApiFailure | undefined {
    if (name.trim() === '') {
      return refusal(400, 'invalid_input');
    }
    const taken = store.some(
      (item) => item.id !== ownId && sameName(item.name, name),
    );
    return taken ? refusal(409, 'name_taken') : undefined;
  }

  function add(name: string, description: string | null, draft: ProcessDraft) {
    created += 1;
    const stored: StoredProcess = {
      id: `p-${created}`,
      name,
      description,
      archived: false,
      revision: 1,
      draft: revisionOf(1, draft.document),
      versions: [],
    };
    store.push(stored);
    return stored;
  }

  function copyName(name: string): string {
    let count = 1;
    while (
      store.some((item) => sameName(item.name, `${name} (cópia ${count})`))
    ) {
      count += 1;
    }
    return `${name} (cópia ${count})`;
  }

  function checkedRevision(
    stored: StoredProcess,
    revision: number,
  ): ApiFailure | undefined {
    return stored.revision === revision
      ? undefined
      : refusal(412, 'precondition_failed');
  }

  function transit(
    operation: 'archiveProcess' | 'restoreProcess',
    id: string,
    revision: number,
    archived: boolean,
  ) {
    const stored = find(id);
    const refused = begin(operation, id);
    if (refused || stored === undefined) {
      return refused ?? refusal(404, 'not_found');
    }
    const stale = checkedRevision(stored, revision);
    if (stale) {
      return stale;
    }
    stored.archived = archived;
    stored.revision += 1;
    return succeeded(summaryOf(stored));
  }

  return {
    calls,
    summaries: () => store.map(summaryOf),
    draftOf: (id) => find(id)?.draft,
    versionsOf: (id) => find(id)?.versions.map((item) => item.summary) ?? [],
    failNext: (operation, failure) => failures.set(operation, failure),
    respondValidation: (answer) => {
      validation = answer;
    },
    respondComparison: (answer) => {
      comparison = answer;
    },
    respondSimulation: (answer) => {
      simulation = answer;
    },
    respondConversion: (answer) => {
      conversion = answer;
    },
    respondContract: (answer) => {
      contractReading = answer;
    },
    rejectNextPublication: (issues) => {
      rejection = issues;
    },
    setNodeTypes: (types) => {
      nodeTypes = types;
    },
    setActivityTypes: (types) => {
      activityTypes = types;
    },
    drop: (id) => {
      const index = store.findIndex((item) => item.id === id);
      if (index >= 0) {
        store.splice(index, 1);
      }
    },
    writeElsewhere: (id, document) => {
      const stored = find(id);
      if (stored === undefined) {
        throw new Error(`Processo ${id} fora do falso.`);
      }
      stored.draft = revisionOf(stored.draft.revision.number + 1, document);
      return stored.draft;
    },
    listProcesses: async ({ archived }) =>
      begin('listProcesses') ??
      succeeded({
        items: store
          .filter((item) => item.archived === archived)
          .map(summaryOf),
        nextCursor: null,
      }),
    createProcess: async ({ name, description, document }) => {
      const refused = begin('createProcess') ?? nameRefusal(name);
      if (refused) {
        return refused;
      }
      const stored = add(
        name.trim(),
        description ?? null,
        revisionOf(1, document),
      );
      return succeeded(summaryOf(stored));
    },
    changeProcess: async ({ processId, name, description, revision }) => {
      const stored = find(processId);
      const refused = begin('changeProcess', processId);
      if (refused || stored === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      const stale =
        checkedRevision(stored, revision) ??
        (name === undefined ? undefined : nameRefusal(name, stored.id));
      if (stale) {
        return stale;
      }
      stored.name = name?.trim() ?? stored.name;
      stored.description =
        description === undefined
          ? stored.description
          : description.trim() || null;
      stored.revision += 1;
      return succeeded(summaryOf(stored));
    },
    archiveProcess: async (transition) =>
      transit(
        'archiveProcess',
        transition.processId,
        transition.revision,
        true,
      ),
    restoreProcess: async (transition) =>
      transit(
        'restoreProcess',
        transition.processId,
        transition.revision,
        false,
      ),
    duplicateProcess: async ({ processId }) => {
      const source = find(processId);
      const refused = begin('duplicateProcess', processId);
      if (refused || source === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      const copy = add(copyName(source.name), source.description, source.draft);
      return succeeded(summaryOf(copy));
    },
    readDraft: async ({ processId }) => {
      const stored = find(processId);
      const refused = begin('readDraft', processId);
      if (refused || stored === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      return succeeded(stored.draft);
    },
    saveDraft: async ({ processId, document, revisionId }) => {
      const stored = find(processId);
      const refused = begin('saveDraft', processId);
      if (refused || stored === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      if (stored.draft.revision.id !== revisionId) {
        return succeeded({ kind: 'stale', current: stored.draft });
      }
      stored.draft = revisionOf(stored.draft.revision.number + 1, document);
      return succeeded({ kind: 'saved', draft: stored.draft });
    },
    listRevisions: async ({ processId }) => {
      const stored = find(processId);
      const refused = begin('listRevisions', processId);
      if (refused || stored === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      return succeeded([{ ...stored.draft.revision, hash: 'hash-draft' }]);
    },
    ...fakeSampleSets(begin, refusal),
    listRevisionPage: async ({ processId }) => {
      const stored = find(processId);
      const refused = begin('listRevisionPage', processId);
      if (refused || stored === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      const revision = { ...stored.draft.revision, hash: 'hash-draft' };
      return succeeded({ items: [revision], nextCursor: null });
    },
    readRevision: async ({ processId }) => {
      const stored = find(processId);
      const refused = begin('readRevision', processId);
      if (refused || stored === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      return succeeded(stored.draft);
    },
    restoreRevision: async ({ processId }) => {
      const stored = find(processId);
      const refused = begin('restoreRevision', processId);
      if (refused || stored === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      const next = stored.draft.revision.number + 1;
      stored.draft = revisionOf(next, stored.draft.document);
      return succeeded(stored.draft);
    },
    listNodeTypes: async () => begin('listNodeTypes') ?? succeeded(nodeTypes),
    listActivityTypes: async () =>
      begin('listActivityTypes') ?? succeeded(activityTypes),
    convertSchema: async ({ schema }) =>
      begin('convertSchema') ?? succeeded(conversion(schema)),
    readContract: async (reading) =>
      begin('readContract', reading.processId) ??
      succeeded(contractReading(reading)),
    validateDocument: async ({ document }) =>
      begin('validateDocument') ?? succeeded(validation(document)),
    compareRevisions: async ({ from, to }) =>
      begin('compareRevisions') ?? succeeded(comparison({ from, to })),
    simulateProcess: async (run) => {
      const stored = find(run.processId);
      const refused = begin('simulateProcess', run.processId);
      if (refused || stored === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      return succeeded(simulation(run));
    },
    listVersions: async ({ processId }) => {
      const stored = find(processId);
      const refused = begin('listVersions', processId);
      if (refused || stored === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      return succeeded(stored.versions.map((item) => item.summary));
    },
    readVersion: async ({ processId, version }) => {
      const stored = find(processId);
      const refused = begin('readVersion', `${processId}@${version}`);
      const found = stored?.versions.find(
        (item) => item.summary.number === version,
      );
      if (refused || found === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      return succeeded({
        version: found.summary,
        document: found.document,
        operations: found.operations,
      });
    },
    publishVersion: async ({ processId, revisionId }) => {
      const stored = find(processId);
      const refused = begin('publishVersion', processId);
      if (refused || stored === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      if (stored.draft.revision.id !== revisionId) {
        return refusal(412, 'precondition_failed');
      }
      if (rejection !== null) {
        const issues = rejection;
        rejection = null;
        return succeeded({ kind: 'invalid-graph', issues });
      }
      const already = stored.versions.some(
        (item) => item.summary.sourceRevision === revisionId,
      );
      if (already) {
        return refusal(409, 'revision_already_published');
      }
      const summary: VersionSummary = {
        number: stored.versions.length + 1,
        hash: `hash-${stored.versions.length + 1}`,
        sourceRevision: revisionId,
        author: FAKE_AUTHOR,
        at: FAKE_PROCESS_TIME,
        active: true,
      };
      stored.versions.push({
        summary,
        document: stored.draft.document,
        operations: [],
      });
      return succeeded({ kind: 'published', version: summary });
    },
    deactivateVersion: async ({ processId, version }) => {
      const stored = find(processId);
      const refused = begin('deactivateVersion', processId);
      const found = stored?.versions.find(
        (item) => item.summary.number === version,
      );
      if (refused || found === undefined) {
        return refused ?? refusal(404, 'not_found');
      }
      found.summary = { ...found.summary, active: false };
      return succeeded(undefined);
    },
  };
}
