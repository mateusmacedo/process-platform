import { requireRevision, revisionOf } from '../revisions';
import type { ServiceHandlers, ServiceRequest } from '../service-types';
import type {
  AttributesRecord,
  GroupRecord,
  MemberRecord,
  NewGroup,
  PersonRecord,
  RoleRecord,
  WorkspaceRecord,
} from './access-records';
import { type AccessWorld, PERMISSION_CATALOG } from './access-world';
import { AGENT_HANDLERS } from './agent-handlers';
import { groupOf, memberOf } from './directory-rules';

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
    revision: revisionOf(workspace),
  };
}

function roleView(role: RoleRecord): RoleRecord {
  return {
    id: role.id,
    name: role.name,
    permissions: [...role.permissions],
    revision: revisionOf(role),
  };
}

/** NOTE: o `access` devolve as pessoas do agrupamento em ordem de id. */
function groupView(group: GroupRecord): GroupRecord {
  return {
    id: group.id,
    kind: group.kind,
    name: group.name,
    members: [...group.members].sort(),
    revision: revisionOf(group),
  };
}

/** Os agrupamentos em que a pessoa está, só com o tipo e o id. */
function groupReferences(workspace: WorkspaceRecord, personId: string) {
  return workspace.groups
    .filter((group) => group.members.includes(personId))
    .map((group) => ({ kind: group.kind, id: group.id }));
}

function memberView(workspace: WorkspaceRecord, member: MemberRecord) {
  const base = {
    personId: member.personId,
    name: member.name,
    email: member.email,
    roles: [...member.roles],
    status: member.status,
    groups: groupReferences(workspace, member.personId),
    attributes: { ...member.attributes },
    revision: revisionOf(member),
  };
  return member.status === 'pending'
    ? { ...base, invitedAt: INVITED_AT }
    : base;
}

function detailsView(workspace: WorkspaceRecord) {
  return {
    ...summaryView(workspace),
    roles: workspace.roles.map(roleView),
    groups: workspace.groups.map(groupView),
    members: workspace.members.map((member) => memberView(workspace, member)),
  };
}

/** NOTE: sem espaço lembrado o campo não vai, e a resposta segue como antes. */
function recentView(world: AccessWorld) {
  const recentWorkspaceIds = world.recentWorkspaceIds();
  return recentWorkspaceIds.length > 0 ? { recentWorkspaceIds } : {};
}

function rememberWorkspace({ world, params }: AccessRequest) {
  world.rememberWorkspace(params.id);
  return { status: NO_CONTENT };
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
      ...recentView(world),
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

function requireWorkspaceRevision({ world, params, ifMatch }: AccessRequest) {
  const current = revisionOf(world.workspace(params.id));
  requireRevision({ ifMatch, current });
}

function requireGroupRevision({ world, params, ifMatch }: AccessRequest) {
  const group = groupOf(world.workspace(params.id), params.groupId);
  requireRevision({ ifMatch, current: revisionOf(group) });
}

function requireMemberRevision({ world, params, ifMatch }: AccessRequest) {
  const member = memberOf(world.workspace(params.id), params.personId);
  requireRevision({ ifMatch, current: revisionOf(member) });
}

/** NOTE: o papel que não existe segue para o mundo, que responde `404`. */
function requireRoleRevision({ world, params, ifMatch }: AccessRequest) {
  const { roles } = world.workspace(params.id);
  const role = roles.find((one) => one.id === params.roleId);
  if (role !== undefined) {
    requireRevision({ ifMatch, current: revisionOf(role) });
  }
}

function renameWorkspace(request: AccessRequest) {
  const { world, params, body } = request;
  requireWorkspaceRevision(request);
  const renamed = world.rename(params.id, (body as Named).name.trim());
  return { status: OK, body: summaryView(renamed) };
}

function deleteWorkspace(request: AccessRequest) {
  const { world, params } = request;
  requireWorkspaceRevision(request);
  world.deleteWorkspace(params.id);
  return { status: NO_CONTENT };
}

function deleteRole(request: AccessRequest) {
  const { world, params } = request;
  requireRoleRevision(request);
  world.deleteRole(params.id, params.roleId);
  return { status: NO_CONTENT };
}

interface InvitationBody extends Drafted {
  readonly roleId: string;
}

function inviteMember({ world, params, body }: AccessRequest) {
  const { email, name, roleId } = body as InvitationBody;
  const member = world.invite({ workspaceId: params.id, email, name, roleId });
  const workspace = world.workspace(params.id);
  return { status: CREATED, body: memberView(workspace, member) };
}

function removeMember(request: AccessRequest) {
  const { world, params } = request;
  requireMemberRevision(request);
  world.removeMember(params.id, params.personId);
  return { status: NO_CONTENT };
}

interface AttributesBody {
  readonly attributes: AttributesRecord;
}

function changeAttributes(request: AccessRequest) {
  const { world, params, body } = request;
  requireMemberRevision(request);
  const member = world.changeAttributes({
    workspaceId: params.id,
    personId: params.personId,
    attributes: (body as AttributesBody).attributes,
  });
  const workspace = world.workspace(params.id);
  return { status: OK, body: memberView(workspace, member) };
}

function createGroup({ world, params, body }: AccessRequest) {
  const { kind, name, members } = body as NewGroup;
  const group = world.createGroup(params.id, {
    kind,
    name: name.trim(),
    members,
  });
  return { status: CREATED, body: groupView(group) };
}

/** NOTE: o tipo não muda; se vier no corpo, o `access` o ignora. */
function changeGroup(request: AccessRequest) {
  const { world, params, body } = request;
  requireGroupRevision(request);
  const { name, members } = body as NewGroup;
  const group = world.changeGroup({
    workspaceId: params.id,
    groupId: params.groupId,
    name: name.trim(),
    members,
  });
  return { status: OK, body: groupView(group) };
}

function deleteGroup(request: AccessRequest) {
  const { world, params } = request;
  requireGroupRevision(request);
  world.deleteGroup(params.id, params.groupId);
  return { status: NO_CONTENT };
}

/**
 * As rotas do `access` que o BFF leva em `/access/*` e que a tela exercita, pelo método e pelo caminho do contrato. A
 * consulta de um membro (`GET /workspaces/{id}/members/{personId}`) é dos serviços de domínio e não passa pelo BFF.
 */
export const ACCESS_HANDLERS: ServiceHandlers<AccessWorld> = {
  ...AGENT_HANDLERS,
  'get /me': viewMe,
  'put /me/recent-workspaces/{id}': rememberWorkspace,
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
  'delete /workspaces/{id}/members/{personId}': removeMember,
  'put /workspaces/{id}/members/{personId}/attributes': changeAttributes,
  'post /workspaces/{id}/groups': createGroup,
  'put /workspaces/{id}/groups/{groupId}': changeGroup,
  'delete /workspaces/{id}/groups/{groupId}': deleteGroup,
};
