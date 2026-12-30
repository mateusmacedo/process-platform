import type {
  SessionAccess,
  SessionUser,
  WorkspaceAccess,
} from '@/core/session/session';

import { createHttpClient, type HttpClient } from './http-client';

/** O que o BFF diz sobre a sessão: logada, sem sessão, ou sem resposta confiável. */
export type SessionCheck =
  | {
      readonly kind: 'signed-in';
      readonly user: SessionUser;
      readonly access: SessionAccess;
      /** Os últimos espaços usados pela pessoa, do mais novo para o mais antigo. */
      readonly recentWorkspaceIds?: readonly string[];
    }
  | { readonly kind: 'signed-out' }
  | { readonly kind: 'unavailable' };

/** `end` encerra a sessão no BFF e termina mesmo quando ele não responde. */
export interface SessionApi {
  readonly current: () => Promise<SessionCheck>;
  readonly end: () => Promise<void>;
}

const SESSION_ROUTE = '/auth/session';
const SIGN_OUT_ROUTE = '/auth/logout';
const UNAUTHORIZED = 401;

/**
 * WHY: o endereço base é vazio porque o painel alcança o BFF pela própria origem; o cookie de sessão é `HttpOnly` e
 * vai sozinho na requisição.
 */
const SAME_ORIGIN = '';

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

function isText(value: unknown): value is string {
  return typeof value === 'string';
}

function userOf(body: Record<string, unknown>): SessionUser | null {
  if (!isRecord(body.user)) {
    return null;
  }
  const { displayName, personId } = body.user;
  if (typeof displayName !== 'string' || displayName === '') {
    return null;
  }
  if (isText(personId) && personId !== '') {
    return { displayName, personId };
  }
  return { displayName };
}

function workspaceIfValid(entry: unknown): WorkspaceAccess[] {
  if (!isRecord(entry) || !isText(entry.id) || !isText(entry.name)) {
    return [];
  }
  const permissions = Array.isArray(entry.permissions)
    ? entry.permissions.filter(isText)
    : [];
  return [{ id: entry.id, name: entry.name, permissions }];
}

/**
 * WHY: a autorização é do servidor e o menu só a usa por conveniência; o que vier fora do formato vira "sem
 * permissão", em vez de derrubar a sessão de quem está logado.
 */
function accessOf(body: Record<string, unknown>): SessionAccess {
  const workspaces = Array.isArray(body.workspaces)
    ? body.workspaces.flatMap(workspaceIfValid)
    : [];
  return { platformAdmin: body.platformAdmin === true, workspaces };
}

function recentOf(body: Record<string, unknown>): readonly string[] {
  const ids = body.recentWorkspaceIds;
  return Array.isArray(ids) ? ids.filter(isText) : [];
}

function sessionOf(body: unknown): SessionCheck {
  if (!isRecord(body)) {
    return { kind: 'unavailable' };
  }
  const user = userOf(body);
  if (user === null) {
    return { kind: 'unavailable' };
  }
  const recentWorkspaceIds = recentOf(body);
  return {
    kind: 'signed-in',
    user,
    access: accessOf(body),
    ...(recentWorkspaceIds.length > 0 ? { recentWorkspaceIds } : {}),
  };
}

/** NOTE: falha de rede, tempo esgotado e resposta fora do formato chegam como valor, pelo cliente HTTP do painel. */
export function createSessionApi(
  client: HttpClient = createHttpClient({ baseUrl: SAME_ORIGIN }),
): SessionApi {
  return {
    async current() {
      const result = await client.request({
        method: 'GET',
        path: SESSION_ROUTE,
      });
      if (!result.ok) {
        const signedOut = result.error.status === UNAUTHORIZED;
        return { kind: signedOut ? 'signed-out' : 'unavailable' };
      }
      return sessionOf(result.value.body);
    },
    async end() {
      await client.request({ method: 'POST', path: SIGN_OUT_ROUTE });
    },
  };
}
