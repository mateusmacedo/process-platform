import { isFilledText, isRecord } from '@/shared/process/stored-values';

/** O limite de nome de espaço e de papel no `access` (`DisplayName.MAX_LENGTH`). */
export const ACCESS_NAME_MAX_LENGTH = 80;

/** Um espaço de trabalho como o `access` lista, com as permissões de quem pergunta nele. */
export interface WorkspaceSummary {
  readonly id: string;
  readonly name: string;
  readonly permissions: readonly string[];
}

export interface WorkspaceRole {
  readonly id: string;
  readonly name: string;
  readonly permissions: readonly string[];
}

/** NOTE: `name` e `email` vêm do provedor de identidade e podem chegar vazios. */
export interface WorkspaceMember {
  readonly personId: string;
  readonly name: string;
  readonly email: string;
  readonly roles: readonly string[];
}

export interface WorkspaceDetails extends WorkspaceSummary {
  readonly roles: readonly WorkspaceRole[];
  readonly members: readonly WorkspaceMember[];
}

export interface Person {
  readonly id: string;
  readonly name: string;
  readonly email: string;
}

/** Uma página da busca de pessoas; `nextCursor` é `null` na última. */
export interface PeoplePage {
  readonly items: readonly Person[];
  readonly nextCursor: string | null;
}

/** Uma página da lista de espaços; `nextCursor` é `null` na última. */
export interface WorkspacesPage {
  readonly items: readonly WorkspaceSummary[];
  readonly nextCursor: string | null;
}

function isText(value: unknown): value is string {
  return typeof value === 'string';
}

function texts(value: unknown): string[] | null {
  if (!Array.isArray(value) || !value.every(isText)) {
    return null;
  }
  return value;
}

/** O formato que o espaço e o papel dividem no contrato do `access`. */
interface NamedPermissions {
  readonly id: string;
  readonly name: string;
  readonly permissions: readonly string[];
}

function toNamedPermissions(value: unknown): NamedPermissions | null {
  if (!isRecord(value) || !isFilledText(value.id) || !isText(value.name)) {
    return null;
  }
  const permissions = texts(value.permissions);
  if (permissions === null) {
    return null;
  }
  return { id: value.id, name: value.name, permissions };
}

export function toWorkspaceSummary(value: unknown): WorkspaceSummary | null {
  return toNamedPermissions(value);
}

export function toRole(value: unknown): WorkspaceRole | null {
  return toNamedPermissions(value);
}

export function toMember(value: unknown): WorkspaceMember | null {
  if (!isRecord(value) || !isFilledText(value.personId)) {
    return null;
  }
  const roles = texts(value.roles);
  if (roles === null) {
    return null;
  }
  return {
    personId: value.personId,
    name: isText(value.name) ? value.name : '',
    email: isText(value.email) ? value.email : '',
    roles,
  };
}

export function toPerson(value: unknown): Person | null {
  if (!isRecord(value) || !isFilledText(value.id)) {
    return null;
  }
  return {
    id: value.id,
    name: isText(value.name) ? value.name : '',
    email: isText(value.email) ? value.email : '',
  };
}

/** NOTE: a lista inteira é recusada quando um item sai do formato, porque a tela de administração edita a lista. */
export function listOf<T>(
  value: unknown,
  read: (item: unknown) => T | null,
): T[] | null {
  if (!Array.isArray(value)) {
    return null;
  }
  const items: T[] = [];
  for (const entry of value) {
    const item = read(entry);
    if (item === null) {
      return null;
    }
    items.push(item);
  }
  return items;
}

export function toWorkspaceDetails(value: unknown): WorkspaceDetails | null {
  const summary = toWorkspaceSummary(value);
  if (summary === null || !isRecord(value)) {
    return null;
  }
  const roles = listOf(value.roles, toRole);
  const members = listOf(value.members, toMember);
  if (roles === null || members === null) {
    return null;
  }
  return { ...summary, roles, members };
}

export function toPeoplePage(value: unknown): PeoplePage | null {
  if (!isRecord(value)) {
    return null;
  }
  const items = listOf(value.items, toPerson);
  if (items === null) {
    return null;
  }
  const nextCursor = isFilledText(value.nextCursor) ? value.nextCursor : null;
  return { items, nextCursor };
}

export function toWorkspacesPage(value: unknown): WorkspacesPage | null {
  if (!isRecord(value)) {
    return null;
  }
  const items = listOf(value.items, toWorkspaceSummary);
  if (items === null) {
    return null;
  }
  const nextCursor = isFilledText(value.nextCursor) ? value.nextCursor : null;
  return { items, nextCursor };
}

/** Nome para a tela: o nome, ou o e-mail quando o provedor não informou o nome. */
export function displayNameOf(person: Pick<Person, 'name' | 'email'>): string {
  if (person.name !== '') {
    return person.name;
  }
  if (person.email !== '') {
    return person.email;
  }
  return 'Pessoa sem nome';
}
