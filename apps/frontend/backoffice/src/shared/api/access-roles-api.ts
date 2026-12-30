import { toRole, type WorkspaceRole } from './access-contract';
import { call, type Keyed, nothing, segment } from './access-routes';
import type { ApiResult } from './api-result';
import type { HttpClient } from './http-client';

export interface RoleDraft {
  readonly name: string;
  readonly permissions: readonly string[];
}

export interface RoleCreation extends Keyed {
  readonly workspaceId: string;
  readonly role: RoleDraft;
}

export interface RoleChange extends Keyed {
  readonly workspaceId: string;
  readonly roleId: string;
  readonly role: RoleDraft;
}

export interface RoleRemoval extends Keyed {
  readonly workspaceId: string;
  readonly roleId: string;
}

/** Os papéis de um espaço. */
export interface AccessRolesApi {
  readonly createRole: (
    creation: RoleCreation,
  ) => Promise<ApiResult<WorkspaceRole>>;
  readonly updateRole: (
    change: RoleChange,
  ) => Promise<ApiResult<WorkspaceRole>>;
  readonly deleteRole: (removal: RoleRemoval) => Promise<ApiResult<void>>;
}

export function createAccessRolesApi(client: HttpClient): AccessRolesApi {
  return {
    createRole: ({ workspaceId, role, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'POST',
          idempotencyKey,
          path: `/workspaces/${segment(workspaceId)}/roles`,
          body: role,
        },
        read: toRole,
      }),
    updateRole: ({ workspaceId, roleId, role, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'PUT',
          idempotencyKey,
          path: `/workspaces/${segment(workspaceId)}/roles/${segment(roleId)}`,
          body: role,
        },
        read: toRole,
      }),
    deleteRole: ({ workspaceId, roleId, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'DELETE',
          idempotencyKey,
          path: `/workspaces/${segment(workspaceId)}/roles/${segment(roleId)}`,
        },
        read: nothing,
      }),
  };
}
