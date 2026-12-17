import type { ServiceHandlers, ServiceRequest } from '../service-types';
import type {
  MemberRecord,
  PersonRecord,
  RoleRecord,
  WorkspaceRecord,
} from './access-records';
import { type AccessWorld, PERMISSION_CATALOG } from './access-world';

const OK = 200;
const CREATED = 201;
const NO_CONTENT = 204;
const INVITED_AT = '2026-12-17T10:00:00Z';

type AccessRequest = ServiceRequest<AccessWorld>;

interface Named {
  readonly name: string;
}

interface Drafted {
  readonly email: string;
  readonly name: string;
}

function personView(person: PersonRecord): PersonRecord {
  return {
    id: person.id,
    name: person.name,
    email: person.email,
    active: person.active,
  };
}

/** WHY: o contrato declara `nextCursor` como texto, sem `null`: a última página não o traz. */
function pageOf<T>(items: readonly T[]): { items: readonly T[] } {
  return { items };
}

function summaryView(workspace: WorkspaceRecord) {
  return {
    id: workspace.id,
    name: workspace.name,
    permissions: [...workspace.permissions],
  };
}

function roleView(role: RoleRecord): RoleRecord {
  return { id: role.id, name: role.name, permissions: [...role.permissions] };
}

function memberView(member: MemberRecord) {
  const base = {
    personId: member.personId,
    name: member.name,
    email: member.email,
    roles: [...member.roles],
    status: member.status,
  };
  return member.status === 'pending'
    ? { ...base, invitedAt: INVITED_AT }
    : base;
}

function detailsView(workspace: WorkspaceRecord) {
  return {
    ...summaryView(workspace),
    roles: workspace.roles.map(roleView),
    members: workspace.members.map(memberView),
  };
}

function viewMe({ world }: AccessRequest) {
  const { me } = world;
  return {
    status: OK,
    body: {
      id: me.id,
      name: me.name,
      email: me.email,
      platformAdmin: me.platformAdmin,
      workspaces: world.workspaces().map(summaryView),
    },
  };
}

function listPermissions() {
  return { status: OK, body: [...PERMISSION_CATALOG] };
}

function searchPeople({ world, query }: AccessRequest) {
  const people = world.searchPeople(query.get('query') ?? '');
  return { status: OK, body: pageOf(people.map(personView)) };
}

function createPerson({ world, body }: AccessRequest) {
  const person = world.createPerson(body as Drafted);
  return { status: CREATED, body: personView(person) };
}

function deactivatePerson({ world, params }: AccessRequest) {
  world.deactivate(params.personId);
  return { status: NO_CONTENT };
}

function reactivatePerson({ world, params }: AccessRequest) {
  world.reactivate(params.personId);
  return { status: NO_CONTENT };
}

function listPlatformAdmins({ world }: AccessRequest) {
  return { status: OK, body: pageOf(world.administrators().map(personView)) };
}

function grantPlatformAdmin({ world, params }: AccessRequest) {
  world.grantAdministration(params.personId);
  return { status: NO_CONTENT };
}

function revokePlatformAdmin({ world, params }: AccessRequest) {
  world.revokeAdministration(params.personId);
  return { status: NO_CONTENT };
}

function listWorkspaces({ world }: AccessRequest) {
  return { status: OK, body: pageOf(world.workspaces().map(summaryView)) };
}

function viewWorkspace({ world, params }: AccessRequest) {
  return { status: OK, body: detailsView(world.workspace(params.id)) };
}

function renameWorkspace({ world, params, body }: AccessRequest) {
  const renamed = world.rename(params.id, (body as Named).name.trim());
  return { status: OK, body: summaryView(renamed) };
}

function deleteWorkspace({ world, params }: AccessRequest) {
  world.deleteWorkspace(params.id);
  return { status: NO_CONTENT };
}

function deleteRole({ world, params }: AccessRequest) {
  world.deleteRole(params.id, params.roleId);
  return { status: NO_CONTENT };
}

interface InvitationBody extends Drafted {
  readonly roleId: string;
}

function inviteMember({ world, params, body }: AccessRequest) {
  const { email, name, roleId } = body as InvitationBody;
  const member = world.invite({ workspaceId: params.id, email, name, roleId });
  return { status: CREATED, body: memberView(member) };
}

/**
 * As 20 rotas do `access` que o BFF leva em `/access/*` e que o painel usa, pelo método e pelo caminho do contrato. A
 * consulta de um membro (`GET /workspaces/{id}/members/{personId}`) é dos serviços de domínio e não passa pelo BFF.
 */
export const ACCESS_HANDLERS: ServiceHandlers<AccessWorld> = {
  'get /me': viewMe,
  'get /permissions': listPermissions,
  'get /people': searchPeople,
  'post /people': createPerson,
  'post /people/{personId}/deactivation': deactivatePerson,
  'post /people/{personId}/reactivation': reactivatePerson,
  'get /platform-admins': listPlatformAdmins,
  'put /platform-admins/{personId}': grantPlatformAdmin,
  'delete /platform-admins/{personId}': revokePlatformAdmin,
  'get /workspaces': listWorkspaces,
  'get /workspaces/{id}': viewWorkspace,
  'patch /workspaces/{id}': renameWorkspace,
  'delete /workspaces/{id}': deleteWorkspace,
  'delete /workspaces/{id}/roles/{roleId}': deleteRole,
  'post /workspaces/{id}/invitations': inviteMember,
};
