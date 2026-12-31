import { toMember, type WorkspaceMember } from './access-contract';
import { call, type Keyed, nothing, segment } from './access-routes';
import type { ApiResult } from './api-result';
import type { HttpClient } from './http-client';

export interface MemberChange extends Keyed {
  /** A revisão do vínculo lido; `0` quando a pessoa ainda não participa. */
  readonly revision: number;
  readonly workspaceId: string;
  readonly personId: string;
  readonly roles: readonly string[];
}

/** O convite por e-mail: o nome é opcional, e o papel é o que a pessoa terá no espaço. */
export interface MemberInvitation extends Keyed {
  readonly workspaceId: string;
  readonly email: string;
  readonly name: string;
  readonly roleId: string;
}

export interface MemberRemoval extends Keyed {
  readonly revision: number;
  readonly workspaceId: string;
  readonly personId: string;
}

/** Os membros de um espaço, inclusive o convite por e-mail. */
export interface AccessMembersApi {
  readonly assignMember: (
    change: MemberChange,
  ) => Promise<ApiResult<WorkspaceMember>>;
  readonly removeMember: (removal: MemberRemoval) => Promise<ApiResult<void>>;
  readonly inviteMember: (
    invitation: MemberInvitation,
  ) => Promise<ApiResult<WorkspaceMember>>;
}

export function createAccessMembersApi(client: HttpClient): AccessMembersApi {
  return {
    assignMember: ({
      workspaceId,
      personId,
      roles,
      revision,
      idempotencyKey,
    }) =>
      call({
        client,
        request: {
          method: 'PUT',
          idempotencyKey,
          ifMatch: revision,
          path: `/workspaces/${segment(workspaceId)}/members/${segment(personId)}`,
          body: { roles },
        },
        read: toMember,
      }),
    removeMember: ({ workspaceId, personId, revision, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'DELETE',
          idempotencyKey,
          ifMatch: revision,
          path: `/workspaces/${segment(workspaceId)}/members/${segment(personId)}`,
        },
        read: nothing,
      }),
    inviteMember: ({ workspaceId, email, name, roleId, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'POST',
          idempotencyKey,
          path: `/workspaces/${segment(workspaceId)}/invitations`,
          body: { email, name, roleId },
        },
        read: toMember,
      }),
  };
}
