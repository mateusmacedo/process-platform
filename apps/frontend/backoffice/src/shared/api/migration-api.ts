import type { ApiResult } from './api-result';
import { call, type InWorkspace, segment, workspacePath } from './board-routes';
import type { HttpClient } from './http-client';
import {
  type MigrationAnalysis,
  type MigrationBatch,
  type MigrationPlan,
  readMigrationAnalysis,
  readMigrationBatch,
  readMigrationPlan,
} from './migration-contract';

export interface OnPlan extends InWorkspace {
  readonly planId: string;
}

export interface OnAnalysis extends OnPlan {
  readonly analysisId: string;
}

export interface OnBatch extends InWorkspace {
  readonly batchId: string;
}

export interface CreatePlan extends InWorkspace {
  readonly processId: string;
  readonly fromVersion?: number;
  readonly toVersion?: number;
  readonly nodeMap?: Readonly<Record<string, string>>;
  readonly idempotencyKey: string;
}

/** O mapa editado, com a revisão lida do plano: o `run` recusa a gravação se o plano mudou depois. */
export interface ReplaceNodeMap extends OnPlan {
  readonly nodeMap: Readonly<Record<string, string>>;
  readonly revision: number;
  readonly idempotencyKey: string;
}

/** A análise pedida: a chave da intenção vai em `Idempotency-Key`, para repetir sem duplicar. */
export interface RequestAnalysis extends OnPlan {
  readonly idempotencyKey: string;
}

export interface StartBatch extends OnPlan {
  readonly analysisId: string;
  readonly runIds: readonly string[];
  readonly idempotencyKey: string;
}

export interface CancelBatch extends OnBatch {
  readonly idempotencyKey: string;
}

export interface MigrationApi {
  readonly createPlan: (
    params: CreatePlan,
  ) => Promise<ApiResult<MigrationPlan>>;
  readonly viewPlan: (params: OnPlan) => Promise<ApiResult<MigrationPlan>>;
  readonly replaceNodeMap: (
    params: ReplaceNodeMap,
  ) => Promise<ApiResult<MigrationPlan>>;
  readonly requestAnalysis: (
    params: RequestAnalysis,
  ) => Promise<ApiResult<MigrationAnalysis>>;
  readonly viewAnalysis: (
    params: OnAnalysis,
  ) => Promise<ApiResult<MigrationAnalysis>>;
  readonly startBatch: (
    params: StartBatch,
  ) => Promise<ApiResult<MigrationBatch>>;
  readonly viewBatch: (params: OnBatch) => Promise<ApiResult<MigrationBatch>>;
  readonly cancelBatch: (
    params: CancelBatch,
  ) => Promise<ApiResult<MigrationBatch>>;
}

function plansPath({ workspaceId }: InWorkspace): string {
  return `${workspacePath({ workspaceId })}/migration-plans`;
}

function planPath(params: OnPlan): string {
  return `${plansPath(params)}/${segment(params.planId)}`;
}

function batchPath(params: OnBatch): string {
  return `${workspacePath(params)}/migration-batches/${segment(params.batchId)}`;
}

/** O cliente de migrações sobre o cliente da API do painel, que já aponta para `/panel-api`. */
export function createMigrationApi(client: HttpClient): MigrationApi {
  return {
    createPlan: (params) =>
      call({
        client,
        request: {
          method: 'POST',
          path: plansPath(params),
          body: planBody(params),
          idempotencyKey: params.idempotencyKey,
        },
        read: readMigrationPlan,
      }),
    viewPlan: (params) =>
      call({
        client,
        request: { method: 'GET', path: planPath(params) },
        read: readMigrationPlan,
      }),
    replaceNodeMap: (params) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: planPath(params),
          body: { nodeMap: params.nodeMap },
          ifMatch: params.revision,
          idempotencyKey: params.idempotencyKey,
        },
        read: readMigrationPlan,
      }),
    requestAnalysis: (params) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${planPath(params)}/analyses`,
          idempotencyKey: params.idempotencyKey,
        },
        read: readMigrationAnalysis,
      }),
    viewAnalysis: (params) =>
      call({
        client,
        request: {
          method: 'GET',
          path: `${planPath(params)}/analyses/${segment(params.analysisId)}`,
        },
        read: readMigrationAnalysis,
      }),
    startBatch: (params) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${planPath(params)}/batches`,
          body: { analysisId: params.analysisId, runIds: params.runIds },
          idempotencyKey: params.idempotencyKey,
        },
        read: readMigrationBatch,
      }),
    viewBatch: (params) =>
      call({
        client,
        request: { method: 'GET', path: batchPath(params) },
        read: readMigrationBatch,
      }),
    cancelBatch: (params) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `${batchPath(params)}/cancellations`,
          idempotencyKey: params.idempotencyKey,
        },
        read: readMigrationBatch,
      }),
  };
}

function planBody(params: CreatePlan): object {
  return {
    processId: params.processId,
    ...(params.fromVersion === undefined
      ? {}
      : { fromVersion: params.fromVersion }),
    ...(params.toVersion === undefined ? {} : { toVersion: params.toVersion }),
    ...(params.nodeMap === undefined ? {} : { nodeMap: params.nodeMap }),
  };
}
