import {
  listOf,
  type Me,
  type PeoplePage,
  type Person,
  type PersonDraft,
  toMe,
  toPeoplePage,
  toPerson,
  toPlatformAdmins,
} from './access-contract';
import { call, type Keyed, nothing, segment } from './access-routes';
import type { ApiResult } from './api-result';
import type { HttpClient } from './http-client';

export interface PersonCreation extends PersonDraft, Keyed {}

export interface PersonTarget extends Keyed {
  readonly personId: string;
}

export interface PeopleSearch {
  readonly query: string;
  readonly cursor?: string;
}

/** As pessoas: quem está logado, a busca, o cadastro, a ativação e os administradores da plataforma. */
export interface AccessPeopleApi {
  readonly me: () => Promise<ApiResult<Me>>;
  readonly permissions: () => Promise<ApiResult<readonly string[]>>;
  readonly searchPeople: (
    search: PeopleSearch,
  ) => Promise<ApiResult<PeoplePage>>;
  readonly createPerson: (
    creation: PersonCreation,
  ) => Promise<ApiResult<Person>>;
  readonly platformAdmins: () => Promise<ApiResult<readonly Person[]>>;
  readonly grantPlatformAdmin: (
    target: PersonTarget,
  ) => Promise<ApiResult<void>>;
  readonly revokePlatformAdmin: (
    target: PersonTarget,
  ) => Promise<ApiResult<void>>;
  readonly deactivatePerson: (target: PersonTarget) => Promise<ApiResult<void>>;
  readonly reactivatePerson: (target: PersonTarget) => Promise<ApiResult<void>>;
}

function readTexts(body: unknown): string[] | null {
  return listOf(body, (item) => (typeof item === 'string' ? item : null));
}

function peoplePath(search: PeopleSearch): string {
  const query = new URLSearchParams({ query: search.query });
  if (search.cursor) {
    query.set('cursor', search.cursor);
  }
  return `/people?${query.toString()}`;
}

export function createAccessPeopleApi(client: HttpClient): AccessPeopleApi {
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
    createPerson: ({ email, name, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'POST',
          path: '/people',
          body: { email, name },
          idempotencyKey,
        },
        read: toPerson,
      }),
    platformAdmins: () =>
      call({
        client,
        request: { method: 'GET', path: '/platform-admins' },
        read: toPlatformAdmins,
      }),
    grantPlatformAdmin: ({ personId, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'PUT',
          idempotencyKey,
          path: `/platform-admins/${segment(personId)}`,
        },
        read: nothing,
      }),
    revokePlatformAdmin: ({ personId, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'DELETE',
          idempotencyKey,
          path: `/platform-admins/${segment(personId)}`,
        },
        read: nothing,
      }),
    deactivatePerson: ({ personId, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'POST',
          idempotencyKey,
          path: `/people/${segment(personId)}/deactivation`,
        },
        read: nothing,
      }),
    reactivatePerson: ({ personId, idempotencyKey }) =>
      call({
        client,
        request: {
          method: 'POST',
          idempotencyKey,
          path: `/people/${segment(personId)}/reactivation`,
        },
        read: nothing,
      }),
  };
}
