import type {
  WorkspaceDetails,
  WorkspaceMember,
  WorkspaceRole,
} from '@/shared/api/access-contract';
import { permissionLabel } from '@/shared/api/permission-labels';

export const LEFT_WORKSPACE_TEXT = 'a pessoa não participa mais do espaço.';

export interface MemberReading {
  readonly workspace: WorkspaceDetails;
  readonly member: WorkspaceMember;
}

export function roleNames({ workspace, member }: MemberReading): string {
  const names: string[] = [];
  for (const roleId of member.roles) {
    const role = workspace.roles.find((candidate) => candidate.id === roleId);
    names.push(role ? role.name : roleId);
  }
  return names.join(', ');
}

export function attributesText(member: WorkspaceMember): string {
  const attributes = Object.entries(member.attributes);
  if (attributes.length === 0) {
    return 'sem atributos';
  }
  return attributes.map(([key, value]) => `${key}: ${value}`).join(', ');
}

export function roleText(role: WorkspaceRole): string {
  const permissions = role.permissions.map(permissionLabel).join(', ');
  return `${role.name} (${permissions})`;
}
