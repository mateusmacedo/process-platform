import type {
  GroupRecord,
  MemberRecord,
  PersonRecord,
  RoleRecord,
  WorkspaceRecord,
} from './access-service/access-records';

export const LEGAL_ID = 'w-legal';
export const LEGAL_NAME = 'Jurídico';

/** O endereço da página do espaço Jurídico (`workspaceHref` do painel). */
export const LEGAL_ADDRESS = `/administracao/espacos/espaco?id=${LEGAL_ID}`;

export const MANAGER_PERMISSIONS: readonly string[] = [
  'workspace:manage',
  'roles:manage',
  'members:manage',
];

/** O único papel do espaço que administra papéis: o `last_admin_role` recusa a exclusão dele. */
export const MANAGER_ROLE: RoleRecord = {
  id: 'r-manager',
  name: 'Gestão',
  permissions: MANAGER_PERMISSIONS,
};

/** Um papel que nenhum membro tem: a exclusão dele dá certo. */
export const READER_ROLE: RoleRecord = {
  id: 'r-reader',
  name: 'Leitor',
  permissions: ['boards:read'],
};

/** Um papel que a Ana tem: a exclusão dele recebe `role_in_use`. */
export const AUDITOR_ROLE: RoleRecord = {
  id: 'r-auditor',
  name: 'Auditoria',
  permissions: ['boards:read', 'processes:read'],
};

export const CARLA: PersonRecord = {
  id: 'person-carla',
  name: 'Carla Dias',
  email: 'carla@exemplo.com',
  active: true,
};

export const BRUNO: PersonRecord = {
  id: 'person-bruno',
  name: 'Bruno Lima',
  email: 'bruno@exemplo.com',
  active: true,
};

const GESTOR: MemberRecord = {
  personId: 'person-e2e',
  name: 'Usuário',
  email: 'usuario@e2e.local',
  roles: [MANAGER_ROLE.id],
  status: 'active',
  attributes: {},
};

export const ANA_MEMBER: MemberRecord = {
  personId: 'person-ana',
  name: 'Ana Souza',
  email: 'ana@e2e.local',
  roles: [AUDITOR_ROLE.id],
  status: 'active',
  attributes: {},
};

/** Um grupo do diretório com a Ana: a remoção dela do espaço a tira daqui. */
export const TAX_GROUP: GroupRecord = {
  id: 'g-tax',
  kind: 'group',
  name: 'Fiscal',
  members: [ANA_MEMBER.personId],
};

/** Uma unidade do diretório sem ninguém. */
export const SOUTH_UNIT: GroupRecord = {
  id: 'u-south',
  kind: 'unit',
  name: 'Filial Sul',
  members: [],
};

/** O espaço Jurídico, sem diretório, visto por quem o administra por inteiro (as três permissões de gestão). */
export function legalWorkspace(
  overrides: Partial<WorkspaceRecord> = {},
): WorkspaceRecord {
  return {
    id: LEGAL_ID,
    name: LEGAL_NAME,
    permissions: MANAGER_PERMISSIONS,
    roles: [MANAGER_ROLE, READER_ROLE, AUDITOR_ROLE],
    groups: [],
    members: [GESTOR, ANA_MEMBER],
    ...overrides,
  };
}

/** Outro espaço, para a lista continuar com algo depois de excluir o Jurídico. */
export function salesWorkspace(): WorkspaceRecord {
  return {
    id: 'w-sales',
    name: 'Vendas',
    permissions: MANAGER_PERMISSIONS,
    roles: [MANAGER_ROLE],
    groups: [],
    members: [GESTOR],
  };
}
