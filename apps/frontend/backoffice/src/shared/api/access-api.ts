import {
  type AccessDirectoryApi,
  createAccessDirectoryApi,
} from './access-directory-api';
import { ACCESS_UNAVAILABLE, withAccessFailures } from './access-failures';
import {
  type AccessMembersApi,
  createAccessMembersApi,
} from './access-members-api';
import {
  type AccessPeopleApi,
  createAccessPeopleApi,
} from './access-people-api';
import { type AccessRolesApi, createAccessRolesApi } from './access-roles-api';
import {
  type AccessWorkspacesApi,
  createAccessWorkspacesApi,
} from './access-workspaces-api';
import { type ApiError, SESSION_EXPIRED_MESSAGE } from './api-result';
import { createHttpClient, type HttpClient } from './http-client';

/**
 * A administração de acesso do painel, sempre pelo BFF (`/access/*`, na própria origem): o BFF troca o cookie pelo
 * `Bearer` de quem está logado, e quem decide a permissão é o serviço `access`.
 */
export interface AccessApi
  extends AccessDirectoryApi,
    AccessPeopleApi,
    AccessWorkspacesApi,
    AccessRolesApi,
    AccessMembersApi {}

const SAME_ORIGIN = '';
const UNAUTHORIZED = 401;
const FORBIDDEN = 403;
const CONFLICT = 409;
const PRECONDITION_FAILED = 412;
const IDENTITY_UNAVAILABLE = 503;
const STATUSES_WITH_SERVER_MESSAGE = new Set([
  400,
  FORBIDDEN,
  404,
  CONFLICT,
  IDENTITY_UNAVAILABLE,
]);

/** O `code` de quando outro agrupamento do mesmo tipo já tem o nome, sem diferenciar maiúsculas. */
export const GROUP_NAME_TAKEN = 'group_name_taken';

const RECORD_CHANGED_TEXT =
  'Este registro foi alterado por outra pessoa depois que você o abriu. Confira o valor atual e tente de novo.';

/** Os `code` com o texto do próprio painel; os outros mostram a mensagem do `access`. */
const TEXT_BY_CODE: ReadonlyMap<string, string> = new Map([
  [
    GROUP_NAME_TAKEN,
    'Já existe outro grupo, cargo ou unidade do mesmo tipo com esse nome.',
  ],
]);

/**
 * O texto de tela de um erro da administração de acesso: o do painel para o `code` que ele traduz, a mensagem do
 * `access` quando ele explica a recusa (entrada inválida, sem permissão, não encontrado, conflito, provedor de
 * identidade fora do ar), ou a mensagem padrão do painel.
 */
export function accessErrorMessage(error: ApiError): string {
  if (error.status === UNAUTHORIZED) {
    return SESSION_EXPIRED_MESSAGE;
  }
  if (error.problem?.type === ACCESS_UNAVAILABLE) {
    return error.message;
  }
  if (error.status === PRECONDITION_FAILED) {
    return RECORD_CHANGED_TEXT;
  }
  const byCode = TEXT_BY_CODE.get(error.problem?.type ?? '');
  if (byCode !== undefined) {
    return byCode;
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

export function createAccessApi(
  transport: HttpClient = createHttpClient({ baseUrl: SAME_ORIGIN }),
): AccessApi {
  const client = withAccessFailures(transport);
  return {
    ...createAccessDirectoryApi(client),
    ...createAccessPeopleApi(client),
    ...createAccessWorkspacesApi(client),
    ...createAccessRolesApi(client),
    ...createAccessMembersApi(client),
  };
}
