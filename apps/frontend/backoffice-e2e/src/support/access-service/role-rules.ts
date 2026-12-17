import { ServiceRefusal } from '../service-refusal';
import type { RoleRecord, WorkspaceRecord } from './access-records';

const CONFLICT = 409;
const ROLES_MANAGE = 'roles:manage';

function conflict(code: string, message: string): ServiceRefusal {
  return new ServiceRefusal({ status: CONFLICT, code, message });
}

function requireNotLastRoleManager(
  workspace: WorkspaceRecord,
  role: RoleRecord,
): void {
  const managesRoles = role.permissions.includes(ROLES_MANAGE);
  const anotherManages = workspace.roles.some(
    (other) => other.id !== role.id && other.permissions.includes(ROLES_MANAGE),
  );
  if (managesRoles && !anotherManages) {
    throw conflict(
      'last_admin_role',
      'Este é o último papel que administra papéis neste espaço',
    );
  }
}

function requireUnused(workspace: WorkspaceRecord, role: RoleRecord): void {
  const inUse = workspace.members.some((member) =>
    member.roles.includes(role.id),
  );
  if (inUse) {
    throw conflict(
      'role_in_use',
      'O papel está atribuído a membros; tire-o deles antes de excluir',
    );
  }
}

/** As recusas do `access` à exclusão de um papel, na ordem dele: o último que administra papéis e depois o papel em uso. */
export function requireDeletableRole(
  workspace: WorkspaceRecord,
  role: RoleRecord,
): void {
  requireNotLastRoleManager(workspace, role);
  requireUnused(workspace, role);
}
