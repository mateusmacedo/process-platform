import type { ActivityType } from './activity-type-contract';
import { toActivityTypes } from './activity-type-contract-readers';
import type { ApiResult } from './api-result';
import type { Page } from './board-contract';
import { call, type InWorkspace, nothing, workspacePath } from './board-routes';
import type {
  ContractReading,
  ContractReadingRequest,
} from './contract-reading-contract';
import { toContractReading } from './contract-reading-readers';
import type { HttpClient } from './http-client';
import type {
  NodeType,
  ProcessDraft,
  ProcessSummary,
  ProcessVersionRead,
  RevisionComparison,
  RevisionSummary,
  ValidationResult,
  VersionSummary,
} from './process-contract';
import {
  toComparison,
  toNodeTypes,
  toProcessDraft,
  toProcessPage,
  toProcessSummary,
  toRevisions,
  toValidation,
  toVersionRead,
  toVersions,
} from './process-contract-readers';
import type {
  DocumentCheck,
  DraftWrite,
  DraftWriting,
  OnProcess,
  OnVersion,
  ProcessChange,
  ProcessCreation,
  ProcessDuplication,
  ProcessesListing,
  ProcessTransition,
  Publication,
  RevisionsComparing,
  SimulationRun,
  VersionPublication,
} from './process-params';
import {
  changeRequest,
  comparisonPath,
  listingPath,
  processPath,
  publishRevision,
  versionPath,
  writeDraft,
} from './process-requests';
import type { SimulationResult } from './process-simulation-contract';
import { toSimulationResult } from './process-simulation-readers';
import type {
  SchemaConversion,
  SchemaConverting,
} from './schema-conversion-contract';
import { toSchemaConversion } from './schema-conversion-readers';

/**
 * As rotas de definição, rascunho, validação, comparação e versões do serviço `process`, pelo BFF, na própria origem
 * (`/panel-api/v1/workspaces/{ws}`), e a simulação do desenho, etapa a etapa e sem estado no servidor.
 */
export interface ProcessApi {
  readonly listProcesses: (
    listing: ProcessesListing,
  ) => Promise<ApiResult<Page<ProcessSummary>>>;
  readonly createProcess: (
    creation: ProcessCreation,
  ) => Promise<ApiResult<ProcessSummary>>;
  readonly changeProcess: (
    change: ProcessChange,
  ) => Promise<ApiResult<ProcessSummary>>;
  readonly archiveProcess: (
    transition: ProcessTransition,
  ) => Promise<ApiResult<ProcessSummary>>;
  readonly restoreProcess: (
    transition: ProcessTransition,
  ) => Promise<ApiResult<ProcessSummary>>;
  readonly duplicateProcess: (
    duplication: ProcessDuplication,
  ) => Promise<ApiResult<ProcessSummary>>;
  readonly readDraft: (on: OnProcess) => Promise<ApiResult<ProcessDraft>>;
  readonly saveDraft: (writing: DraftWriting) => Promise<ApiResult<DraftWrite>>;
  readonly listRevisions: (
    on: OnProcess,
  ) => Promise<ApiResult<readonly RevisionSummary[]>>;
  readonly listNodeTypes: (
    on: InWorkspace,
  ) => Promise<ApiResult<readonly NodeType[]>>;
  /** O catálogo de atividades automáticas, todas as versões, para o editor escolher a de cada bloco. */
  readonly listActivityTypes: (
    on: InWorkspace,
  ) => Promise<ApiResult<readonly ActivityType[]>>;
  /** Tira de um JSON Schema a estrutura de um item de dados e diz o que não coube; não grava nada. */
  readonly convertSchema: (
    converting: SchemaConverting,
  ) => Promise<ApiResult<SchemaConversion>>;
  /** Lê o arquivo de um contrato e lista as operações ou propõe as definições; não grava nada. */
  readonly readContract: (
    reading: ContractReadingRequest,
  ) => Promise<ApiResult<ContractReading>>;
  readonly validateDocument: (
    check: DocumentCheck,
  ) => Promise<ApiResult<ValidationResult>>;
  readonly compareRevisions: (
    comparing: RevisionsComparing,
  ) => Promise<ApiResult<RevisionComparison>>;
  readonly simulateProcess: (
    run: SimulationRun,
  ) => Promise<ApiResult<SimulationResult>>;
  readonly listVersions: (
    on: OnProcess,
  ) => Promise<ApiResult<readonly VersionSummary[]>>;
  readonly readVersion: (
    on: OnVersion,
  ) => Promise<ApiResult<ProcessVersionRead>>;
  readonly publishVersion: (
    publication: VersionPublication,
  ) => Promise<ApiResult<Publication>>;
  readonly deactivateVersion: (on: OnVersion) => Promise<ApiResult<void>>;
}

/** O cliente de processos sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createProcessApi(client: HttpClient): ProcessApi {
  return {
    listProcesses: (listing) =>
      call({
        client,
        request: { method: 'GET', path: listingPath(listing) },
        read: toProcessPage,
      }),
    createProcess: (creation) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${workspacePath(creation)}/processes`,
          body: {
            name: creation.name,
            description: creation.description,
            document: creation.document,
          },
        },
        read: toProcessSummary,
      }),
    changeProcess: (change) =>
      call({ client, request: changeRequest(change), read: toProcessSummary }),
    archiveProcess: (transition) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${processPath(transition)}/archive`,
          ifMatch: transition.revision,
        },
        read: toProcessSummary,
      }),
    restoreProcess: (transition) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${processPath(transition)}/restore`,
          ifMatch: transition.revision,
        },
        read: toProcessSummary,
      }),
    duplicateProcess: (duplication) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${processPath(duplication)}/duplicates`,
          idempotencyKey: duplication.idempotencyKey,
        },
        read: toProcessSummary,
      }),
    readDraft: (on) =>
      call({
        client,
        request: { method: 'GET', path: `${processPath(on)}/draft` },
        read: toProcessDraft,
      }),
    saveDraft: (writing) => writeDraft(client, writing),
    listRevisions: (on) =>
      call({
        client,
        request: { method: 'GET', path: `${processPath(on)}/draft/revisions` },
        read: toRevisions,
      }),
    listNodeTypes: (on) =>
      call({
        client,
        request: { method: 'GET', path: `${workspacePath(on)}/node-types` },
        read: toNodeTypes,
      }),
    listActivityTypes: (on) =>
      call({
        client,
        request: {
          method: 'GET',
          path: `${workspacePath(on)}/activity-types`,
        },
        read: toActivityTypes,
      }),
    convertSchema: (converting) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${workspacePath(converting)}/schema-conversions`,
          body: { schema: converting.schema },
        },
        read: toSchemaConversion,
      }),
    readContract: ({ fileName, content, kind, operations, ...on }) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${processPath(on)}/contract-readings`,
          body: {
            fileName,
            content,
            kind,
            ...(operations && { operations }),
          },
        },
        read: toContractReading,
      }),
    validateDocument: (check) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${processPath(check)}/validations`,
          body: { document: check.document },
        },
        read: toValidation,
      }),
    compareRevisions: (comparing) =>
      call({
        client,
        request: { method: 'GET', path: comparisonPath(comparing) },
        read: toComparison,
      }),
    simulateProcess: (run) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${processPath(run)}/simulations`,
          body: {
            document: run.document,
            input: run.input,
            answers: run.answers,
            ...(run.start !== undefined && { start: run.start }),
          },
        },
        read: toSimulationResult,
      }),
    listVersions: (on) =>
      call({
        client,
        request: { method: 'GET', path: `${processPath(on)}/versions` },
        read: toVersions,
      }),
    readVersion: (on) =>
      call({
        client,
        request: { method: 'GET', path: versionPath(on) },
        read: toVersionRead,
      }),
    publishVersion: (publication) => publishRevision(client, publication),
    deactivateVersion: (on) =>
      call({
        client,
        request: { method: 'POST', path: `${versionPath(on)}/deactivation` },
        read: nothing,
      }),
  };
}
