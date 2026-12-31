import {
  type GroupKind,
  type MemberAttributes,
  toGroup,
  toMember,
  type WorkspaceGroup,
  type WorkspaceMember,
} from './access-contract';
import { call, type Keyed, nothing, segment } from './access-routes';
import type { ApiResult } from './api-result';
import type { HttpClient } from './http-client';

/** O nome e as pessoas de um agrupamento; `members` é a lista completa, e quem não está nela sai. */
export interface GroupDraft {
  readonly name: string;
  readonly members: readonly string[];
}

export interface GroupCreation extends Keyed {
  readonly workspaceId: string;
  readonly kind: GroupKind;
  readonly group: GroupDraft;
}

/** NOTE: o tipo não muda depois de criado. */
export interface GroupChange extends Keyed {
  readonly revision: number;
  readonly workspaceId: string;
  readonly groupId: string;
  readonly group: GroupDraft;
}

export interface GroupRemoval extends Keyed {
  readonly revision: number;
  readonly workspaceId: string;
  readonly groupId: string;
}

/** Os atributos do membro, completos: o que não vem sai, e o objeto vazio tira todos. */
export interface MemberAttributesChange extends Keyed {
  readonly revision: number;
  readonly workspaceId: string;
  readonly personId: string;
  readonly attributes: MemberAttributes;
}

/**
 * As gravações do diretório do espaço: grupos, cargos, unidades e atributos de membro. A leitura vem no espaço
 * (`AccessApi.workspace`), que todo membro pode ler; gravar pede `workspace:manage`.
 */
export interface AccessDirectoryApi {
  readonly createGroup: (
    creation: GroupCreation,
  ) => Promise<ApiResult<WorkspaceGroup>>;
  readonly updateGroup: (
    change: GroupChange,
  ) => Promise<ApiResult<WorkspaceGroup>>;
  readonly deleteGroup: (removal: GroupRemoval) => Promise<ApiResult<void>>;
  readonly changeMemberAttributes: (
    change: MemberAttributesChange,
  ) => Promise<ApiResult<WorkspaceMember>>;
}

export function createAccessDirectoryApi(
  client: HttpClient,
): AccessDirectoryApi {
  return {
    createGroup: ({ workspaceId, kind, group, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'POST',
          idempotencyKey,
          path: `/workspaces/${segment(workspaceId)}/groups`,
          body: { kind, name: group.name, members: group.members },
        },
        read: toGroup,
      }),
    updateGroup: ({ workspaceId, groupId, group, revision, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'PUT',
          idempotencyKey,
          ifMatch: revision,
          path: `/workspaces/${segment(workspaceId)}/groups/${segment(groupId)}`,
          body: { name: group.name, members: group.members },
        },
        read: toGroup,
      }),
    deleteGroup: ({ workspaceId, groupId, revision, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'DELETE',
          idempotencyKey,
          ifMatch: revision,
          path: `/workspaces/${segment(workspaceId)}/groups/${segment(groupId)}`,
        },
        read: nothing,
      }),
    changeMemberAttributes: ({
      workspaceId,
      personId,
      attributes,
      revision,
      idempotencyKey,
    }) =>
      call({
        client,
        request: {
          method: 'PUT',
          idempotencyKey,
          ifMatch: revision,
          path: `/workspaces/${segment(workspaceId)}/members/${segment(personId)}/attributes`,
          body: { attributes },
        },
        read: toMember,
      }),
  };
}
