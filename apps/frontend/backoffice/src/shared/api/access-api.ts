import {
  listOf,
  type Me,
  type PeoplePage,
  type Person,
  type PersonDraft,
  toMe,
  toMember,
  toPeoplePage,
  toPerson,
  toPlatformAdmins,
  toRole,
  toWorkspaceDetails,
  toWorkspaceSummary,
  toWorkspacesPage,
  type WorkspaceDetails,
  type WorkspaceMember,
  type WorkspaceRole,
  type WorkspaceSummary,
  type WorkspacesPage,
} from './access-contract';
import {
  type ApiError,
  type ApiResult,
  failed,
  SESSION_EXPIRED_MESSAGE,
  succeeded,
} from './api-result';
import {
  createHttpClient,
  type HttpClient,
  type HttpRequest,
} from './http-client';

export interface RoleDraft {
  readonly name: string;
  readonly permissions: readonly string[];
}

export interface RoleCreation {
  readonly workspaceId: string;
  readonly role: RoleDraft;
}

export interface RoleChange {
  readonly workspaceId: string;
  readonly roleId: string;
  readonly role: RoleDraft;
}

export interface WorkspaceRename {
  readonly workspaceId: string;
  readonly name: string;
}

export interface MemberChange {
  readonly workspaceId: string;
  readonly personId: string;
  readonly roles: readonly string[];
}

/** O convite por e-mail: o nome é opcional, e o papel é o que a pessoa terá no espaço. */
export interface MemberInvitation {
  readonly workspaceId: string;
  readonly email: string;
  readonly name: string;
  readonly roleId: string;
}

export interface RoleRemoval {
  readonly workspaceId: string;
  readonly roleId: string;
}

export interface MemberRemoval {
  readonly workspaceId: string;
  readonly personId: string;
}

export interface PeopleSearch {
  readonly query: string;
  readonly cursor?: string;
}

export interface WorkspacesListing {
  readonly cursor?: string;
}

/**
 * A administração de acesso do painel, sempre pelo BFF (`/access/*`, na própria origem): o BFF troca o cookie pelo
 * `Bearer` de quem está logado, e quem decide a permissão é o serviço `access`.
 */
export interface AccessApi {
  readonly me: () => Promise<ApiResult<Me>>;
  readonly permissions: () => Promise<ApiResult<readonly string[]>>;
  readonly searchPeople: (
    search: PeopleSearch,
  ) => Promise<ApiResult<PeoplePage>>;
  readonly createPerson: (draft: PersonDraft) => Promise<ApiResult<Person>>;
  readonly platformAdmins: () => Promise<ApiResult<readonly Person[]>>;
  readonly grantPlatformAdmin: (personId: string) => Promise<ApiResult<void>>;
  readonly revokePlatformAdmin: (personId: string) => Promise<ApiResult<void>>;
  readonly deactivatePerson: (personId: string) => Promise<ApiResult<void>>;
  readonly reactivatePerson: (personId: string) => Promise<ApiResult<void>>;
  readonly workspaces: (
    listing?: WorkspacesListing,
  ) => Promise<ApiResult<WorkspacesPage>>;
  readonly createWorkspace: (
    name: string,
  ) => Promise<ApiResult<WorkspaceSummary>>;
  readonly workspace: (id: string) => Promise<ApiResult<WorkspaceDetails>>;
  readonly renameWorkspace: (
    rename: WorkspaceRename,
  ) => Promise<ApiResult<WorkspaceSummary>>;
  readonly deleteWorkspace: (workspaceId: string) => Promise<ApiResult<void>>;
  readonly createRole: (
    creation: RoleCreation,
  ) => Promise<ApiResult<WorkspaceRole>>;
  readonly updateRole: (
    change: RoleChange,
  ) => Promise<ApiResult<WorkspaceRole>>;
  readonly deleteRole: (removal: RoleRemoval) => Promise<ApiResult<void>>;
  readonly assignMember: (
    change: MemberChange,
  ) => Promise<ApiResult<WorkspaceMember>>;
  readonly removeMember: (removal: MemberRemoval) => Promise<ApiResult<void>>;
  readonly inviteMember: (
    invitation: MemberInvitation,
  ) => Promise<ApiResult<WorkspaceMember>>;
}

const ACCESS_PREFIX = '/access';
const SAME_ORIGIN = '';
const UNAUTHORIZED = 401;
const FORBIDDEN = 403;
const CONFLICT = 409;
const IDENTITY_UNAVAILABLE = 503;
const STATUSES_WITH_SERVER_MESSAGE = new Set([
  400,
  FORBIDDEN,
  404,
  CONFLICT,
  IDENTITY_UNAVAILABLE,
]);

/**
 * O texto de tela de um erro da administração de acesso: a mensagem do `access` quando ele explica a recusa (entrada
 * inválida, sem permissão, não encontrado, conflito, provedor de identidade fora do ar), ou a mensagem padrão do painel.
 */
export function accessErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED_MESSAGE;
  }
  const fromServer = error.problem?.title;
  if (
    fromServer &&
    error.status !== undefined &&
    STATUSES_WITH_SERVER_MESSAGE.has(error.status)
  ) {
    return fromServer;
  }
  if (error.status === FORBIDDEN) {
    return 'Você não tem permissão para fazer isso.';
  }
  return error.message;
}

function segment(value: string): string {
  return encodeURIComponent(value);
}

interface ReadParams<T> {
  readonly client: HttpClient;
  readonly request: HttpRequest;
  readonly read: (body: unknown) => T | null;
}

async function call<T>(params: ReadParams<T>): Promise<ApiResult<T>> {
  const { client, request, read } = params;
  const result = await client.request({
    ...request,
    path: `${ACCESS_PREFIX}${request.path}`,
  });
  if (!result.ok) {
    return result;
  }
  const value = read(result.value.body);
  if (value === null) {
    return failed({ kind: 'unexpected', status: result.value.status });
  }
  return succeeded(value);
}

function readTexts(body: unknown): string[] | null {
  return listOf(body, (item) => (typeof item === 'string' ? item : null));
}

function nothing(): undefined {
  return undefined;
}

function peoplePath(search: PeopleSearch): string {
  const query = new URLSearchParams({ query: search.query });
  if (search.cursor) {
    query.set('cursor', search.cursor);
  }
  return `/people?${query.toString()}`;
}

function workspacesPath(listing: WorkspacesListing): string {
  if (!listing.cursor) {
    return '/workspaces';
  }
  const query = new URLSearchParams({ cursor: listing.cursor });
  return `/workspaces?${query.toString()}`;
}

export function createAccessApi(
  client: HttpClient = createHttpClient({ baseUrl: SAME_ORIGIN }),
): AccessApi {
  return {
    me: () =>
      call({
        client,
        request: { method: 'GET', path: '/me' },
        read: toMe,
      }),
    permissions: () =>
      call({
        client,
        request: { method: 'GET', path: '/permissions' },
        read: readTexts,
      }),
    searchPeople: (search) =>
      call({
        client,
        request: { method: 'GET', path: peoplePath(search) },
        read: toPeoplePage,
      }),
    createPerson: ({ email, name }) =>
      call({
        client,
        request: { method: 'POST', path: '/people', body: { email, name } },
        read: toPerson,
      }),
    platformAdmins: () =>
      call({
        client,
        request: { method: 'GET', path: '/platform-admins' },
        read: toPlatformAdmins,
      }),
    grantPlatformAdmin: (personId) =>
      call({
        client,
        request: {
          method: 'PUT',
          path: `/platform-admins/${segment(personId)}`,
        },
        read: nothing,
      }),
    revokePlatformAdmin: (personId) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: `/platform-admins/${segment(personId)}`,
        },
        read: nothing,
      }),
    deactivatePerson: (personId) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `/people/${segment(personId)}/deactivation`,
        },
        read: nothing,
      }),
    reactivatePerson: (personId) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `/people/${segment(personId)}/reactivation`,
        },
        read: nothing,
      }),
    workspaces: (listing = {}) =>
      call({
        client,
        request: { method: 'GET', path: workspacesPath(listing) },
        read: toWorkspacesPage,
      }),
    createWorkspace: (name) =>
      call({
        client,
        request: { method: 'POST', path: '/workspaces', body: { name } },
        read: toWorkspaceSummary,
      }),
    workspace: (id) =>
      call({
        client,
        request: { method: 'GET', path: `/workspaces/${segment(id)}` },
        read: toWorkspaceDetails,
      }),
    renameWorkspace: ({ workspaceId, name }) =>
      call({
        client,
        request: {
          method: 'PATCH',
          path: `/workspaces/${segment(workspaceId)}`,
          body: { name },
        },
        read: toWorkspaceSummary,
      }),
    deleteWorkspace: (workspaceId) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: `/workspaces/${segment(workspaceId)}`,
        },
        read: nothing,
      }),
    createRole: ({ workspaceId, role }) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `/workspaces/${segment(workspaceId)}/roles`,
          body: role,
        },
        read: toRole,
      }),
    updateRole: ({ workspaceId, roleId, role }) =>
      call({
        client,
        request: {
          method: 'PUT',
          path: `/workspaces/${segment(workspaceId)}/roles/${segment(roleId)}`,
          body: role,
        },
        read: toRole,
      }),
    deleteRole: ({ workspaceId, roleId }) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: `/workspaces/${segment(workspaceId)}/roles/${segment(roleId)}`,
        },
        read: nothing,
      }),
    assignMember: ({ workspaceId, personId, roles }) =>
      call({
        client,
        request: {
          method: 'PUT',
          path: `/workspaces/${segment(workspaceId)}/members/${segment(personId)}`,
          body: { roles },
        },
        read: toMember,
      }),
    removeMember: ({ workspaceId, personId }) =>
      call({
        client,
        request: {
          method: 'DELETE',
          path: `/workspaces/${segment(workspaceId)}/members/${segment(personId)}`,
        },
        read: nothing,
      }),
    inviteMember: ({ workspaceId, email, name, roleId }) =>
      call({
        client,
        request: {
          method: 'POST',
          path: `/workspaces/${segment(workspaceId)}/invitations`,
          body: { email, name, roleId },
        },
        read: toMember,
      }),
  };
}
