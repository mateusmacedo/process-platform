import {
  listOf,
  type PeoplePage,
  toMember,
  toPeoplePage,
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
import { type ApiError, type ApiResult, failed, succeeded } from './api-result';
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

export interface MemberChange {
  readonly workspaceId: string;
  readonly personId: string;
  readonly roles: readonly string[];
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
  readonly permissions: () => Promise<ApiResult<readonly string[]>>;
  readonly searchPeople: (
    search: PeopleSearch,
  ) => Promise<ApiResult<PeoplePage>>;
  readonly workspaces: (
    listing?: WorkspacesListing,
  ) => Promise<ApiResult<WorkspacesPage>>;
  readonly createWorkspace: (
    name: string,
  ) => Promise<ApiResult<WorkspaceSummary>>;
  readonly workspace: (id: string) => Promise<ApiResult<WorkspaceDetails>>;
  readonly createRole: (
    creation: RoleCreation,
  ) => Promise<ApiResult<WorkspaceRole>>;
  readonly updateRole: (
    change: RoleChange,
  ) => Promise<ApiResult<WorkspaceRole>>;
  readonly assignMember: (
    change: MemberChange,
  ) => Promise<ApiResult<WorkspaceMember>>;
  readonly removeMember: (removal: MemberRemoval) => Promise<ApiResult<void>>;
}

const ACCESS_PREFIX = '/access';
const SAME_ORIGIN = '';
const UNAUTHORIZED = 401;
const FORBIDDEN = 403;
const CONFLICT = 409;
const STATUSES_WITH_SERVER_MESSAGE = new Set([400, FORBIDDEN, 404, CONFLICT]);

/**
 * O texto de tela de um erro da administração de acesso: a mensagem do `access` quando ele explica a recusa (entrada
 * inválida, sem permissão, não encontrado, conflito), ou a mensagem padrão do painel.
 */
export function accessErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return 'Sua sessão expirou. Entre de novo para continuar.';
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
  };
}
