import { notFound } from '../service-refusal';
import { ConnectionStore } from './connections';
import { PartnerStore } from './partners';
import {
  FIXED_TIME,
  type IssueBody,
  type JsonObject,
  type SimulationBody,
  type SimulationRequest,
  type StoredProcess,
  type StoredRevision,
  type StoredVersion,
  type ValidationBody,
} from './records';
import { SampleSetStore } from './sample-sets';
import {
  hashOf,
  revisionOf,
  sameName,
  type VersionSeed,
  versionOf,
} from './stored';

const FIRST_REVISION = 1;

const NO_ISSUES: ValidationBody = { issues: [], levels: [] };

/** O que a simulação responde quando o teste não dá a resposta dele: o desenho não começa, sem motivo. */
const NOT_STARTED: SimulationBody = {
  status: 'not-started',
  finished: false,
  applied: 0,
  trail: [],
  open: [],
  states: {},
  takenExits: [],
  data: {},
  issues: [],
};

export interface ProcessSeed {
  readonly id: string;
  readonly name: string;
  readonly description?: string;
  readonly archived?: boolean;
  /** O rascunho gravado. */
  readonly draft: JsonObject;
  /** As versões publicadas, da primeira à última. */
  readonly versions?: readonly VersionSeed[];
}

export interface ProcessWorldParams {
  readonly workspaceId: string;
  /** Quem grava pela tela: a pessoa logada. */
  readonly author: string;
}

/** O que a validação responde para o desenho em edição. */
export type ValidationAnswer = (document: JsonObject) => ValidationBody;

/** O que a simulação responde para o desenho, os dados de exemplo e as respostas pedidos. */
export type SimulationAnswer = (request: SimulationRequest) => SimulationBody;

/**
 * O estado do serviço `process` simulado, novo em cada teste: os processos do workspace ativo, com o rascunho, as
 * revisões e as versões de cada um, as conexões, os parceiros, e o que a validação e a simulação respondem.
 */
export class ProcessWorld {
  private readonly revisionDocuments = new WeakMap<
    StoredRevision,
    JsonObject
  >();
  readonly workspaceId: string;
  /** As conexões do workspace: semeie com `connections.seed(...)` e marque o uso com `connections.markInUse(id)`. */
  readonly connections: ConnectionStore;
  /** Os conjuntos de exemplo: semeie com `sampleSets.seed(...)` e leia com `sampleSets.list(processId)`. */
  readonly sampleSets = new SampleSetStore();
  /** Os parceiros do workspace: semeie com `partners.seed(...)` e leia com `partners.list()` e `partners.get(id)`. */
  readonly partners: PartnerStore;
  private readonly author: string;
  private readonly store: StoredProcess[] = [];
  private created = 0;
  private validation: ValidationAnswer = () => NO_ISSUES;
  private simulation: SimulationAnswer = () => NOT_STARTED;
  private rejection: readonly IssueBody[] | null = null;

  constructor({ workspaceId, author }: ProcessWorldParams) {
    this.workspaceId = workspaceId;
    this.author = author;
    this.connections = new ConnectionStore(workspaceId);
    this.partners = new PartnerStore(workspaceId);
  }

  /**
   * Põe o processo no serviço, no lugar do que tiver o mesmo id. O rascunho fica na revisão da última versão quando é
   * igual a ela (a tela não vê alteração por publicar) e numa revisão a mais quando difere.
   */
  seed(seed: ProcessSeed): void {
    const { author } = this;
    const versions = (seed.versions ?? []).map((version, index) =>
      versionOf({ number: index + 1, seed: version, author }),
    );
    const last = versions.at(-1);
    const unpublished = last === undefined || last.hash !== hashOf(seed.draft);
    const number = Math.max(
      FIRST_REVISION,
      versions.length + (unpublished ? 1 : 0),
    );
    const revision = revisionOf({ number, author, document: seed.draft });
    const stored: StoredProcess = {
      id: seed.id,
      name: seed.name,
      description: seed.description ?? null,
      archived: seed.archived ?? false,
      revision: FIRST_REVISION,
      draft: { revision, document: seed.draft },
      revisions: [revision],
      versions,
    };
    this.revisionDocuments.set(revision, seed.draft);
    const index = this.store.findIndex((item) => item.id === seed.id);
    if (index >= 0) {
      this.store.splice(index, 1, stored);
      return;
    }
    this.store.push(stored);
  }

  private nextId(): string {
    let id: string;
    do {
      this.created += 1;
      id = `process-${this.created}`;
    } while (this.find(id) !== undefined);
    return id;
  }

  all(): readonly StoredProcess[] {
    return this.store;
  }

  find(id: string): StoredProcess | undefined {
    return this.store.find((item) => item.id === id);
  }

  /** O processo do workspace, ou a recusa `404 not_found` como o serviço a faz. */
  get(id: string): StoredProcess {
    const stored = this.find(id);
    if (stored === undefined) {
      throw notFound(`O processo ${id} não existe no workspace.`);
    }
    return stored;
  }

  nameTakenBy(name: string): StoredProcess | undefined {
    return this.store.find((item) => sameName(item.name, name));
  }

  /** O nome da cópia: o do original com ` (cópia n)`, no primeiro `n` livre. */
  copyName(name: string): string {
    let copy = 1;
    while (this.nameTakenBy(`${name} (cópia ${copy})`) !== undefined) {
      copy += 1;
    }
    return `${name} (cópia ${copy})`;
  }

  /** Cria o processo com o rascunho na revisão 1 e sem versão. */
  create(fields: {
    readonly name: string;
    readonly description: string | null;
    readonly document: JsonObject;
  }): StoredProcess {
    const revision = revisionOf({
      number: FIRST_REVISION,
      author: this.author,
      document: fields.document,
    });
    const stored: StoredProcess = {
      id: this.nextId(),
      name: fields.name,
      description: fields.description,
      archived: false,
      revision: FIRST_REVISION,
      draft: { revision, document: fields.document },
      revisions: [revision],
      versions: [],
    };
    this.revisionDocuments.set(revision, fields.document);
    this.store.push(stored);
    return stored;
  }

  /** O desenho gravado na revisão, ou `undefined` na que o teste semeou só com o rascunho corrente. */
  documentOfRevision(revision: StoredRevision): JsonObject | undefined {
    return this.revisionDocuments.get(revision);
  }

  /** Grava o rascunho numa revisão nova, em nome de `author`. */
  saveDraft({
    stored,
    document,
    author = this.author,
    restoredFrom,
  }: {
    readonly stored: StoredProcess;
    readonly document: JsonObject;
    readonly author?: string;
    readonly restoredFrom?: number;
  }): StoredRevision {
    const number = stored.draft.revision.number + 1;
    const saved = revisionOf({ number, author, document });
    const revision =
      restoredFrom === undefined ? saved : { ...saved, restoredFrom };
    stored.draft = { revision, document };
    stored.revisions.push(revision);
    this.revisionDocuments.set(revision, document);
    return revision;
  }

  /** Publica a revisão corrente do rascunho como a próxima versão. */
  publish(stored: StoredProcess): StoredVersion {
    const version: StoredVersion = {
      number: stored.versions.length + 1,
      hash: stored.draft.revision.hash,
      sourceRevision: stored.draft.revision.id,
      author: this.author,
      at: FIXED_TIME,
      active: true,
      document: stored.draft.document,
    };
    stored.versions.push(version);
    return version;
  }

  /** O rascunho como outra pessoa o gravaria: a próxima gravação da tela recebe o `412`. */
  writeElsewhere({
    id,
    document,
    author,
  }: {
    readonly id: string;
    readonly document: JsonObject;
    readonly author: string;
  }): StoredRevision {
    return this.saveDraft({ stored: this.get(id), document, author });
  }

  /** O texto do rascunho gravado, ou texto vazio sem o processo; use com `expect.poll` para esperar a gravação. */
  draftText(id: string): string {
    const stored = this.find(id);
    return stored === undefined ? '' : JSON.stringify(stored.draft.document);
  }

  /** Os números das versões publicadas, na ordem. */
  versionNumbers(id: string): readonly number[] {
    return this.find(id)?.versions.map((version) => version.number) ?? [];
  }

  /** A partir daqui, a validação responde com o que `answer` calcular; por padrão, nenhum problema. */
  answerValidation(answer: ValidationAnswer): void {
    this.validation = answer;
  }

  validate(document: JsonObject): ValidationBody {
    return this.validation(document);
  }

  /** A partir daqui, a simulação responde com o que `answer` calcular; por padrão, o desenho não começa. */
  answerSimulation(answer: SimulationAnswer): void {
    this.simulation = answer;
  }

  simulate(request: SimulationRequest): SimulationBody {
    return this.simulation(request);
  }

  /** A próxima publicação é recusada com `422 invalid_graph` e estes problemas; as seguintes voltam ao normal. */
  rejectNextPublication(issues: readonly IssueBody[]): void {
    this.rejection = issues;
  }

  takeRejection(): readonly IssueBody[] | null {
    const issues = this.rejection;
    this.rejection = null;
    return issues;
  }
}
