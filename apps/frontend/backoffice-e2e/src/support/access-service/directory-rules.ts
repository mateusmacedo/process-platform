import { ServiceRefusal } from '../service-refusal';
import type {
  AttributesRecord,
  GroupRecord,
  MemberRecord,
  WorkspaceRecord,
} from './access-records';

const INVALID = 400;
const NOT_FOUND = 404;
const CONFLICT = 409;
const GROUP_KINDS: readonly string[] = ['group', 'position', 'unit'];
const ATTRIBUTE_KEY = /^[a-z][a-z0-9_]{0,39}$/;

function invalidInput(message: string): ServiceRefusal {
  return new ServiceRefusal({
    status: INVALID,
    code: 'invalid_input',
    message,
  });
}

function normalized(name: string): string {
  return name.trim().toLowerCase();
}

function requireParticipants(
  workspace: WorkspaceRecord,
  people: readonly string[],
): void {
  for (const personId of people) {
    const participates = workspace.members.some(
      (member) => member.personId === personId,
    );
    if (!participates) {
      throw invalidInput(`A pessoa não participa deste espaço: ${personId}`);
    }
  }
}

/** WHY: o nome é único por tipo no espaço, sem diferenciar maiúsculas; o próprio agrupamento não conta. */
function requireFreeName(workspace: WorkspaceRecord, group: GroupRecord): void {
  const taken = workspace.groups.some(
    (other) =>
      other.id !== group.id &&
      other.kind === group.kind &&
      normalized(other.name) === normalized(group.name),
  );
  if (taken) {
    throw new ServiceRefusal({
      status: CONFLICT,
      code: 'group_name_taken',
      message: 'Outro agrupamento deste tipo já tem esse nome',
    });
  }
}

/** O agrupamento do espaço, ou a recusa do `access` a quem cita um que não existe. */
export function groupOf(
  workspace: WorkspaceRecord,
  groupId: string,
): GroupRecord {
  const group = workspace.groups.find((one) => one.id === groupId);
  if (group === undefined) {
    throw new ServiceRefusal({
      status: NOT_FOUND,
      code: 'not_found',
      message: 'Agrupamento não encontrado',
    });
  }
  return group;
}

/** O espaço com o agrupamento novo ou alterado, depois das recusas do `access` na ordem dele. */
export function withGroup(
  workspace: WorkspaceRecord,
  group: GroupRecord,
): WorkspaceRecord {
  if (!GROUP_KINDS.includes(group.kind)) {
    throw invalidInput(`Tipo de agrupamento desconhecido: ${group.kind}`);
  }
  requireParticipants(workspace, group.members);
  requireFreeName(workspace, group);
  const others = workspace.groups.filter((other) => other.id !== group.id);
  return { ...workspace, groups: [...others, group] };
}

export function withoutGroup(
  workspace: WorkspaceRecord,
  groupId: string,
): WorkspaceRecord {
  groupOf(workspace, groupId);
  return {
    ...workspace,
    groups: workspace.groups.filter((group) => group.id !== groupId),
  };
}

/** O membro do espaço, ou a recusa do `access` a quem cita quem não participa. */
export function memberOf(
  workspace: WorkspaceRecord,
  personId: string,
): MemberRecord {
  const member = workspace.members.find((one) => one.personId === personId);
  if (member === undefined) {
    throw new ServiceRefusal({
      status: NOT_FOUND,
      code: 'not_found',
      message: 'Membro não encontrado',
    });
  }
  return member;
}

/** Quem sai do espaço sai também dos agrupamentos dele, na mesma gravação. */
export function withoutMember(
  workspace: WorkspaceRecord,
  personId: string,
): WorkspaceRecord {
  memberOf(workspace, personId);
  return {
    ...workspace,
    members: workspace.members.filter((one) => one.personId !== personId),
    groups: workspace.groups.map((group) => ({
      ...group,
      members: group.members.filter((one) => one !== personId),
    })),
  };
}

/** Os atributos do membro trocados por inteiro: o que não vem sai. */
export function memberWithAttributes(
  member: MemberRecord,
  attributes: AttributesRecord,
): MemberRecord {
  for (const [key, value] of Object.entries(attributes)) {
    if (!ATTRIBUTE_KEY.test(key)) {
      throw invalidInput(`A chave do atributo está fora do formato: ${key}`);
    }
    if (value.trim() === '') {
      throw invalidInput(`O atributo ${key} está sem valor`);
    }
  }
  return { ...member, attributes };
}
