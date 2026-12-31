import {
  isCount,
  isFilledText,
  isRecord,
} from '@/shared/process/stored-values';

/** O limite de nome de espaço e de papel no `access` (`DisplayName.MAX_LENGTH`). */
export const ACCESS_NAME_MAX_LENGTH = 80;

/** O limite de e-mail de pessoa no `access` (`Profile.MAX_EMAIL_LENGTH`). */
export const ACCESS_EMAIL_MAX_LENGTH = 254;

/** O teto de pessoas de um agrupamento do diretório no `access` (`DirectoryGroup.MAX_MEMBERS`). */
export const GROUP_MAX_MEMBERS = 1000;

/** Os tipos de agrupamento do diretório do espaço, na ordem da tela; a organização é o espaço inteiro. */
export const GROUP_KINDS = ['group', 'position', 'unit'] as const;

export type GroupKind = (typeof GROUP_KINDS)[number];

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
  /** A revisão lida, enviada em `If-Match` para alterar ou excluir o papel. */
  readonly revision: number;
}

/** O agrupamento citado por tipo e id; o nome dele está em `WorkspaceDetails.groups`. */
export interface GroupReference {
  readonly kind: GroupKind;
  readonly id: string;
}

/** Um grupo, cargo ou unidade do diretório do espaço, com o `personId` de cada pessoa. Não dá permissão nenhuma. */
export interface WorkspaceGroup extends GroupReference {
  readonly name: string;
  readonly members: readonly string[];
  readonly revision: number;
}

/** `pending` é o convite que a pessoa ainda não aceitou entrando pela primeira vez. */
export type MemberStatus = 'active' | 'pending';

/** NOTE: `name` e `email` vêm do provedor de identidade e podem chegar vazios. */
export interface WorkspaceMember {
  readonly personId: string;
  readonly name: string;
  readonly email: string;
  readonly roles: readonly string[];
  readonly status: MemberStatus;
  /** Os agrupamentos do diretório em que a pessoa está. */
  readonly groups: readonly GroupReference[];
  /** A chave e o valor de cada atributo da pessoa neste espaço. */
  readonly attributes: MemberAttributes;
  /** A revisão do vínculo da pessoa com o espaço. */
  readonly revision: number;
}

export type MemberAttributes = Readonly<Record<string, string>>;

export interface WorkspaceDetails extends WorkspaceSummary {
  readonly revision: number;
  readonly roles: readonly WorkspaceRole[];
  readonly groups: readonly WorkspaceGroup[];
  readonly members: readonly WorkspaceMember[];
}

/** NOTE: `active` é falso para a pessoa desativada: ela continua na lista, mas não entra nem age na plataforma. */
export interface Person {
  readonly id: string;
  readonly name: string;
  readonly email: string;
  readonly active: boolean;
}

/** Os dados de uma pessoa nova: o provedor manda o convite para o e-mail. */
export interface PersonDraft {
  readonly email: string;
  readonly name: string;
}

/** Quem está logado e os espaços de que participa, como o `GET /me` do `access` devolve. */
export interface Me extends Person {
  readonly platformAdmin: boolean;
  readonly workspaces: readonly WorkspaceSummary[];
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

function toRevision(value: unknown): number | null {
  return isRecord(value) && isCount(value.revision) ? value.revision : null;
}

export function toRole(value: unknown): WorkspaceRole | null {
  const role = toNamedPermissions(value);
  const revision = toRevision(value);
  if (role === null || revision === null) {
    return null;
  }
  return { ...role, revision };
}

const GROUP_KIND_VALUES: readonly unknown[] = GROUP_KINDS;

function isGroupKind(value: unknown): value is GroupKind {
  return GROUP_KIND_VALUES.includes(value);
}

function toGroupReference(value: unknown): GroupReference | null {
  if (!isRecord(value) || !isFilledText(value.id) || !isGroupKind(value.kind)) {
    return null;
  }
  return { kind: value.kind, id: value.id };
}

export function toGroup(value: unknown): WorkspaceGroup | null {
  const reference = toGroupReference(value);
  if (reference === null || !isRecord(value) || !isText(value.name)) {
    return null;
  }
  const members = texts(value.members);
  const revision = toRevision(value);
  if (members === null || revision === null) {
    return null;
  }
  return { ...reference, name: value.name, members, revision };
}

function toAttributes(value: unknown): MemberAttributes | null {
  if (!isRecord(value)) {
    return null;
  }
  const attributes: Record<string, string> = {};
  for (const [key, attribute] of Object.entries(value)) {
    if (!isText(attribute)) {
      return null;
    }
    attributes[key] = attribute;
  }
  return attributes;
}

/** NOTE: o `access` de antes do diretório não manda `groups` nem `attributes`; a falta deles é não ter nenhum. */
export function toMember(value: unknown): WorkspaceMember | null {
  if (!isRecord(value) || !isFilledText(value.personId)) {
    return null;
  }
  const roles = texts(value.roles);
  const groups = listOf(value.groups ?? [], toGroupReference);
  const attributes = toAttributes(value.attributes ?? {});
  const revision = toRevision(value);
  if (roles === null || groups === null || attributes === null) {
    return null;
  }
  if (revision === null) {
    return null;
  }
  return {
    personId: value.personId,
    name: isText(value.name) ? value.name : '',
    email: isText(value.email) ? value.email : '',
    roles,
    status: value.status === 'pending' ? 'pending' : 'active',
    groups,
    attributes,
    revision,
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
    active: value.active !== false,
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

/** NOTE: como em `toMember`, a falta de `groups` é um espaço sem diretório. */
export function toWorkspaceDetails(value: unknown): WorkspaceDetails | null {
  const summary = toWorkspaceSummary(value);
  if (summary === null || !isRecord(value)) {
    return null;
  }
  const roles = listOf(value.roles, toRole);
  const groups = listOf(value.groups ?? [], toGroup);
  const members = listOf(value.members, toMember);
  const revision = toRevision(value);
  if (roles === null || groups === null || members === null) {
    return null;
  }
  if (revision === null) {
    return null;
  }
  return { ...summary, revision, roles, groups, members };
}

export function toMe(value: unknown): Me | null {
  const person = toPerson(value);
  if (person === null || !isRecord(value)) {
    return null;
  }
  const workspaces = listOf(value.workspaces, toWorkspaceSummary);
  if (workspaces === null) {
    return null;
  }
  return { ...person, platformAdmin: value.platformAdmin === true, workspaces };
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

/** NOTE: a lista dos administradores da plataforma vem como `{ items }`, sem cursor: o grupo é pequeno. */
export function toPlatformAdmins(value: unknown): Person[] | null {
  if (!isRecord(value)) {
    return null;
  }
  return listOf(value.items, toPerson);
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
