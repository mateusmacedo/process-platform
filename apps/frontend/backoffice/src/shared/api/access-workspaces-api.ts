import {
  toWorkspaceDetails,
  toWorkspaceSummary,
  toWorkspacesPage,
  type WorkspaceDetails,
  type WorkspaceSummary,
  type WorkspacesPage,
} from './access-contract';
import { call, type Keyed, nothing, segment } from './access-routes';
import type { ApiResult } from './api-result';
import type { HttpClient } from './http-client';

export interface WorkspaceRename extends Keyed {
  readonly revision: number;
  readonly workspaceId: string;
  readonly name: string;
}

export interface WorkspaceCreation extends Keyed {
  readonly name: string;
}

export interface WorkspaceRemoval extends Keyed {
  readonly revision: number;
  readonly workspaceId: string;
}

export interface WorkspacesListing {
  readonly cursor?: string;
}

/** Os espaços de trabalho: lista, criação, leitura, nome e exclusão. */
export interface AccessWorkspacesApi {
  readonly workspaces: (
    listing?: WorkspacesListing,
  ) => Promise<ApiResult<WorkspacesPage>>;
  readonly createWorkspace: (
    creation: WorkspaceCreation,
  ) => Promise<ApiResult<WorkspaceSummary>>;
  readonly workspace: (id: string) => Promise<ApiResult<WorkspaceDetails>>;
  readonly renameWorkspace: (
    rename: WorkspaceRename,
  ) => Promise<ApiResult<WorkspaceSummary>>;
  readonly deleteWorkspace: (
    removal: WorkspaceRemoval,
  ) => Promise<ApiResult<void>>;
}

function workspacesPath(listing: WorkspacesListing): string {
  if (!listing.cursor) {
    return '/workspaces';
  }
  const query = new URLSearchParams({ cursor: listing.cursor });
  return `/workspaces?${query.toString()}`;
}

export function createAccessWorkspacesApi(
  client: HttpClient,
): AccessWorkspacesApi {
  return {
    workspaces: (listing = {}) =>
      call({
        client,
        request: { method: 'GET', path: workspacesPath(listing) },
        read: toWorkspacesPage,
      }),
    createWorkspace: ({ name, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'POST',
          path: '/workspaces',
          body: { name },
          idempotencyKey,
        },
        read: toWorkspaceSummary,
      }),
    workspace: (id) =>
      call({
        client,
        request: { method: 'GET', path: `/workspaces/${segment(id)}` },
        read: toWorkspaceDetails,
      }),
    renameWorkspace: ({ workspaceId, name, revision, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'PATCH',
          idempotencyKey,
          ifMatch: revision,
          path: `/workspaces/${segment(workspaceId)}`,
          body: { name },
        },
        read: toWorkspaceSummary,
      }),
    deleteWorkspace: ({ workspaceId, revision, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'DELETE',
          idempotencyKey,
          ifMatch: revision,
          path: `/workspaces/${segment(workspaceId)}`,
        },
        read: nothing,
      }),
  };
}
