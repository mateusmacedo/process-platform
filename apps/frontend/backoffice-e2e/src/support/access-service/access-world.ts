import { nextRevision } from '../revisions';
import { ServiceRefusal } from '../service-refusal';
import type {
  AttributesChange,
  ElsewhereRename,
  GroupChanges,
  GroupRecord,
  InjectedFailure,
  MemberRecord,
  MeRecord,
  NewGroup,
  PersonRecord,
  WorkspaceRecord,
} from './access-records';
import { AgentRegistry } from './agent-registry';
import {
  groupOf,
  memberOf,
  memberWithAttributes,
  withGroup,
  withoutGroup,
  withoutMember,
} from './directory-rules';
import { requireDeletableRole } from './role-rules';

const FORBIDDEN = 403;
const NOT_FOUND = 404;
const CONFLICT = 409;

/** WHY: o catálogo do `access` (`GET /access/permissions`), na ordem em que o serviço o devolve. */
export const PERMISSION_CATALOG: readonly string[] = [
  'workspace:manage',
  'roles:manage',
  'members:manage',
  'boards:read',
  'boards:create',
  'boards:update',
  'boards:delete',
  'processes:read',
  'processes:create',
  'processes:update',
  'processes:publish',
  'tasks:read',
  'tasks:complete',
  'tasks:assign',
  'executions:read',
  'executions:start',
  'executions:manage',
  'executions:migrate',
  'suggestions:read',
  'suggestions:manage',
];

/** A pessoa logada por padrão: a mesma do e2e, que administra a plataforma. */
export const DEFAULT_ME: MeRecord = {
  id: 'person-e2e',
  name: 'Usuário',
  email: 'usuario@e2e.local',
  active: true,
  platformAdmin: true,
};

const RECENT_WORKSPACES_LIMIT = 5;

function refuse(status: number, code: string, message: string): ServiceRefusal {
  return new ServiceRefusal({ status, code, message });
}

function sameText(left: string, right: string): boolean {
  return left.trim().toLowerCase() === right.trim().toLowerCase();
}

/**
 * O estado do `access` simulado, novo em cada teste: as pessoas, quem administra a plataforma e os espaços com os
 * papéis, o diretório e os membros. Aplica as regras de domínio que a tela exercita (papel em uso, último papel que
 * administra papéis, nome de agrupamento repetido, convite de quem já participa, e-mail que já existe, última pessoa
 * que administra a plataforma). Não confere a permissão de quem chama: a tela decide pelas `permissions` do espaço,
 * que o teste semeia.
 */
export class AccessWorld {
  me: MeRecord;
  readonly agents = new AgentRegistry();
  private readonly peopleById = new Map<string, PersonRecord>();
  private readonly administratorIds = new Set<string>();
  private readonly workspacesById = new Map<string, WorkspaceRecord>();
  private readonly failures = new Map<string, InjectedFailure>();
  private sequence = 0;
  private recentIds: readonly string[] = [];

  constructor(me: MeRecord = DEFAULT_ME) {
    this.me = me;
    this.register(me);
  }

  /** Troca quem está logado para o `access`; vale na próxima leitura de `GET /access/me`. */
  signInAs(me: MeRecord): void {
    this.me = me;
    this.register(me);
  }

  private register(me: MeRecord): void {
    this.peopleById.set(me.id, {
      id: me.id,
      name: me.name,
      email: me.email,
      active: me.active,
    });
    if (me.platformAdmin) {
      this.administratorIds.add(me.id);
    }
  }

  seedPerson(person: PersonRecord, options: { administrator?: boolean } = {}) {
    this.peopleById.set(person.id, person);
    if (options.administrator === true) {
      this.administratorIds.add(person.id);
    }
  }

  /** Os membros do espaço já são pessoas do `access`, para o convite a quem já tem cadastro achá-las pelo e-mail. */
  seedWorkspace(workspace: WorkspaceRecord): void {
    this.workspacesById.set(workspace.id, workspace);
    for (const member of workspace.members) {
      if (!this.peopleById.has(member.personId)) {
        this.peopleById.set(member.personId, {
          id: member.personId,
          name: member.name,
          email: member.email,
          active: true,
        });
      }
    }
  }

  /** Outra pessoa renomeou o espaço com a tela aberta: o nome e a revisão mudam. */
  renameElsewhere({ workspaceId, name }: ElsewhereRename): void {
    const workspace = this.workspace(workspaceId);
    this.save({ ...workspace, name, revision: nextRevision(workspace) });
  }

  /**
   * Toda chamada da operação recebe esta recusa até `recover`. WHY: em desenvolvimento o React chama o efeito duas
   * vezes, e uma recusa de uma chamada só seria vencida pela segunda.
   */
  /** Os espaços usados por último pela pessoa logada, do mais recente ao mais antigo. */
  recentWorkspaceIds(): readonly string[] {
    return this.recentIds;
  }

  rememberWorkspace(workspaceId: string): void {
    if (this.find(workspaceId) === undefined) {
      throw refuse(404, 'not_found', 'Espaço não encontrado');
    }
    const others = this.recentIds.filter((id) => id !== workspaceId);
    this.recentIds = [workspaceId, ...others].slice(0, RECENT_WORKSPACES_LIMIT);
  }

  failOperation(failure: InjectedFailure): void {
    this.failures.set(failure.operation, failure);
  }

  recover(operation: string): void {
    this.failures.delete(operation);
  }

  currentFailure(operation: string): ServiceRefusal | null {
    const failure = this.failures.get(operation);
    if (failure === undefined) {
      return null;
    }
    return refuse(failure.status, failure.code, failure.message);
  }

  administrators(): readonly PersonRecord[] {
    return this.listOf(this.administratorIds);
  }

  isAdministrator(personId: string): boolean {
    return this.administratorIds.has(personId);
  }

  person(personId: string): PersonRecord {
    const person = this.peopleById.get(personId);
    if (person === undefined) {
      throw refuse(NOT_FOUND, 'not_found', 'Pessoa não encontrada');
    }
    return person;
  }

  findPerson(personId: string): PersonRecord | undefined {
    return this.peopleById.get(personId);
  }

  searchPeople(query: string): readonly PersonRecord[] {
    const text = query.trim().toLowerCase();
    return [...this.peopleById.values()].filter(
      (person) =>
        person.name.toLowerCase().includes(text) ||
        person.email.toLowerCase().includes(text),
    );
  }

  createPerson(draft: { email: string; name: string }): PersonRecord {
    const exists = [...this.peopleById.values()].some((person) =>
      sameText(person.email, draft.email),
    );
    if (exists) {
      throw refuse(
        CONFLICT,
        'identity_exists',
        'A pessoa já existe no provedor de identidade.',
      );
    }
    const person = { ...draft, id: this.nextId('person'), active: true };
    this.peopleById.set(person.id, person);
    return person;
  }

  grantAdministration(personId: string): void {
    const person = this.person(personId);
    if (!person.active) {
      throw refuse(FORBIDDEN, 'person_inactive', 'Esta pessoa está desativada');
    }
    this.administratorIds.add(personId);
  }

  revokeAdministration(personId: string): void {
    this.person(personId);
    this.requireAnotherActiveAdministrator(personId);
    this.administratorIds.delete(personId);
  }

  deactivate(personId: string): void {
    const person = this.person(personId);
    this.requireAnotherActiveAdministrator(personId);
    this.peopleById.set(personId, { ...person, active: false });
  }

  reactivate(personId: string): void {
    const person = this.person(personId);
    if (person.active) {
      throw refuse(CONFLICT, 'already_active', 'A pessoa já está ativa');
    }
    this.peopleById.set(personId, { ...person, active: true });
  }

  workspaces(): readonly WorkspaceRecord[] {
    return [...this.workspacesById.values()];
  }

  workspace(workspaceId: string): WorkspaceRecord {
    const workspace = this.workspacesById.get(workspaceId);
    if (workspace === undefined) {
      throw refuse(NOT_FOUND, 'not_found', 'Workspace não encontrado');
    }
    return workspace;
  }

  find(workspaceId: string): WorkspaceRecord | undefined {
    return this.workspacesById.get(workspaceId);
  }

  rename(workspaceId: string, name: string): WorkspaceRecord {
    const workspace = this.workspace(workspaceId);
    const renamed = { ...workspace, name, revision: nextRevision(workspace) };
    this.workspacesById.set(workspaceId, renamed);
    return renamed;
  }

  deleteWorkspace(workspaceId: string): void {
    this.workspace(workspaceId);
    this.workspacesById.delete(workspaceId);
  }

  deleteRole(workspaceId: string, roleId: string): void {
    const workspace = this.workspace(workspaceId);
    const role = workspace.roles.find((one) => one.id === roleId);
    if (role === undefined) {
      throw refuse(NOT_FOUND, 'not_found', 'Papel não encontrado');
    }
    requireDeletableRole(workspace, role);
    this.workspacesById.set(workspaceId, {
      ...workspace,
      roles: workspace.roles.filter((one) => one.id !== roleId),
    });
  }

  createGroup(workspaceId: string, draft: NewGroup): GroupRecord {
    const group = { ...draft, id: this.nextId('group') };
    this.save(withGroup(this.workspace(workspaceId), group));
    return group;
  }

  changeGroup(changes: GroupChanges): GroupRecord {
    const { workspaceId, groupId, name, members } = changes;
    const workspace = this.workspace(workspaceId);
    const current = groupOf(workspace, groupId);
    const revision = nextRevision(current);
    const group = { ...current, name, members, revision };
    this.save(withGroup(workspace, group));
    return group;
  }

  deleteGroup(workspaceId: string, groupId: string): void {
    this.save(withoutGroup(this.workspace(workspaceId), groupId));
  }

  changeAttributes(change: AttributesChange): MemberRecord {
    const { workspaceId, personId, attributes } = change;
    const workspace = this.workspace(workspaceId);
    const current = memberOf(workspace, personId);
    const changed = {
      ...memberWithAttributes(current, attributes),
      revision: nextRevision(current),
    };
    this.save({
      ...workspace,
      members: workspace.members.map((member) =>
        member.personId === personId ? changed : member,
      ),
    });
    return changed;
  }

  removeMember(workspaceId: string, personId: string): void {
    const supervised = this.agents.supervisedBy(workspaceId, personId);
    if (supervised.length > 0) {
      throw refuse(
        CONFLICT,
        'supervisor_in_use',
        `A pessoa supervisiona os agentes: ${supervised.join(', ')}. Defina outra supervisora antes de removê-la do espaço`,
      );
    }
    this.save(withoutMember(this.workspace(workspaceId), personId));
  }

  invite(invitation: {
    workspaceId: string;
    email: string;
    name: string;
    roleId: string;
  }): MemberRecord {
    const workspace = this.workspace(invitation.workspaceId);
    if (!workspace.roles.some((role) => role.id === invitation.roleId)) {
      throw refuse(
        400,
        'invalid_input',
        `Papel desconhecido: ${invitation.roleId}`,
      );
    }
    const known = [...this.peopleById.values()].find((person) =>
      sameText(person.email, invitation.email),
    );
    const person =
      known ??
      this.createPerson({ email: invitation.email, name: invitation.name });
    const alreadyMember = workspace.members.some(
      (member) => member.personId === person.id,
    );
    if (alreadyMember) {
      throw refuse(
        CONFLICT,
        'already_member',
        'A pessoa já participa deste espaço',
      );
    }
    const member: MemberRecord = {
      personId: person.id,
      name: person.name,
      email: person.email,
      roles: [invitation.roleId],
      status: known === undefined ? 'pending' : 'active',
      attributes: {},
    };
    this.workspacesById.set(workspace.id, {
      ...workspace,
      members: [...workspace.members, member],
    });
    return member;
  }

  private save(workspace: WorkspaceRecord): void {
    this.workspacesById.set(workspace.id, workspace);
  }

  private requireAnotherActiveAdministrator(personId: string): void {
    const target = this.peopleById.get(personId);
    const targetCounts =
      target?.active === true && this.administratorIds.has(personId);
    if (!targetCounts) {
      return;
    }
    const others = this.administrators().filter(
      (person) => person.active && person.id !== personId,
    );
    if (others.length === 0) {
      throw refuse(
        CONFLICT,
        'last_platform_admin',
        'Esta é a última pessoa que administra a plataforma',
      );
    }
  }

  private listOf(ids: ReadonlySet<string>): PersonRecord[] {
    const people: PersonRecord[] = [];
    for (const id of ids) {
      const person = this.peopleById.get(id);
      if (person !== undefined) {
        people.push(person);
      }
    }
    return people;
  }

  private nextId(prefix: string): string {
    this.sequence += 1;
    return `${prefix}-new-${this.sequence}`;
  }
}
