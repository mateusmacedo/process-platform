import type { ReactNode } from 'react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import type { AccessApi } from '@/shared/api/access-api';
import type {
  Me,
  WorkspaceDetails,
  WorkspaceGroup,
  WorkspaceSummary,
} from '@/shared/api/access-contract';
import { type ApiResult, failed, succeeded } from '@/shared/api/api-result';
import { ToastProvider } from '@/shared/ui/toast';

export const LEGAL: WorkspaceSummary = {
  id: 'w-1',
  name: 'Jurídico',
  permissions: ['members:manage', 'roles:manage'],
};

export const LEGAL_DETAILS: WorkspaceDetails = {
  ...LEGAL,
  revision: 5,
  roles: [
    {
      id: 'r-reader',
      name: 'Leitor',
      permissions: ['boards:read'],
      revision: 2,
    },
    {
      id: 'r-admin',
      name: 'Gestor',
      permissions: ['members:manage', 'roles:manage'],
      revision: 3,
    },
  ],
  groups: [],
  members: [
    {
      personId: 'p-ana',
      name: 'Ana',
      email: 'ana@example.com',
      roles: ['r-admin'],
      status: 'active',
      groups: [],
      attributes: {},
      revision: 4,
    },
    {
      personId: 'p-bia',
      name: '',
      email: 'bia@example.com',
      roles: ['r-reader'],
      status: 'active',
      groups: [],
      attributes: {},
      revision: 6,
    },
  ],
};

export const TAX_GROUP: WorkspaceGroup = {
  id: 'g-tax',
  kind: 'group',
  name: 'Fiscal',
  members: ['p-ana'],
  revision: 7,
};

export const SOUTH_UNIT: WorkspaceGroup = {
  id: 'u-south',
  kind: 'unit',
  name: 'Sul',
  members: [],
  revision: 8,
};

/** O espaço visto por quem administra o diretório: dois grupos, uma unidade, nenhum cargo e a Ana com um atributo. */
export const DIRECTORY_DETAILS: WorkspaceDetails = {
  ...LEGAL_DETAILS,
  permissions: ['members:manage', 'roles:manage', 'workspace:manage'],
  groups: [
    TAX_GROUP,
    SOUTH_UNIT,
    {
      id: 'g-buy',
      kind: 'group',
      name: 'Compras',
      members: ['p-bia', 'p-ana'],
      revision: 9,
    },
  ],
  members: [
    {
      personId: 'p-ana',
      name: 'Ana',
      email: 'ana@example.com',
      roles: ['r-admin'],
      status: 'active',
      groups: [
        { kind: 'group', id: 'g-tax' },
        { kind: 'group', id: 'g-buy' },
      ],
      attributes: { regiao: 'Sul' },
      revision: 4,
    },
    {
      personId: 'p-bia',
      name: '',
      email: 'bia@example.com',
      roles: ['r-reader'],
      status: 'pending',
      groups: [{ kind: 'group', id: 'g-buy' }],
      attributes: {},
      revision: 6,
    },
  ],
};

export const ME: Me = {
  id: 'p-ana',
  name: 'Ana',
  email: 'ana@example.com',
  active: true,
  platformAdmin: false,
  workspaces: [LEGAL],
};

export const PERMISSION_CATALOG = [
  'workspace:manage',
  'roles:manage',
  'members:manage',
  'boards:read',
];

/** Erro como o `access` responde pelo BFF: o status e a mensagem dele. */
export function accessFailure(
  status: number,
  message: string,
  code = 'forbidden',
): ApiResult<never> {
  return failed({
    kind: status >= 500 ? 'server' : 'invalid',
    status,
    problem: { type: code, title: message, status },
  });
}

/** A administração de acesso com respostas prontas; cada teste troca o que precisa. */
export function fakeAccessApi(overrides: Partial<AccessApi> = {}): AccessApi {
  return {
    me: vi.fn(() => Promise.resolve(succeeded(ME))),
    permissions: vi.fn(() => Promise.resolve(succeeded(PERMISSION_CATALOG))),
    searchPeople: vi.fn(() =>
      Promise.resolve(succeeded({ items: [], nextCursor: null })),
    ),
    createPerson: vi.fn(({ email, name }) =>
      Promise.resolve(succeeded({ id: 'p-new', name, email, active: true })),
    ),
    platformAdmins: vi.fn(() => Promise.resolve(succeeded([]))),
    grantPlatformAdmin: vi.fn(() => Promise.resolve(succeeded(undefined))),
    revokePlatformAdmin: vi.fn(() => Promise.resolve(succeeded(undefined))),
    deactivatePerson: vi.fn(() => Promise.resolve(succeeded(undefined))),
    reactivatePerson: vi.fn(() => Promise.resolve(succeeded(undefined))),
    workspaces: vi.fn(() =>
      Promise.resolve(succeeded({ items: [LEGAL], nextCursor: null })),
    ),
    createWorkspace: vi.fn(({ name }) =>
      Promise.resolve(succeeded({ id: 'w-new', name, permissions: [] })),
    ),
    workspace: vi.fn(() => Promise.resolve(succeeded(LEGAL_DETAILS))),
    renameWorkspace: vi.fn(({ workspaceId, name }) =>
      Promise.resolve(succeeded({ id: workspaceId, name, permissions: [] })),
    ),
    deleteWorkspace: vi.fn(() => Promise.resolve(succeeded(undefined))),
    createRole: vi.fn(({ role }) =>
      Promise.resolve(succeeded({ id: 'r-new', ...role })),
    ),
    updateRole: vi.fn(({ roleId, role }) =>
      Promise.resolve(succeeded({ id: roleId, ...role })),
    ),
    deleteRole: vi.fn(() => Promise.resolve(succeeded(undefined))),
    assignMember: vi.fn(({ personId, roles }) =>
      Promise.resolve(
        succeeded({
          personId,
          name: '',
          email: '',
          roles,
          status: 'active' as const,
          groups: [],
          attributes: {},
        }),
      ),
    ),
    removeMember: vi.fn(() => Promise.resolve(succeeded(undefined))),
    inviteMember: vi.fn(({ email, name, roleId }) =>
      Promise.resolve(
        succeeded({
          personId: 'p-invited',
          name,
          email,
          roles: [roleId],
          status: 'pending' as const,
          groups: [],
          attributes: {},
        }),
      ),
    ),
    createGroup: vi.fn(({ kind, group }) =>
      Promise.resolve(succeeded({ id: 'g-new', kind, ...group })),
    ),
    updateGroup: vi.fn(({ groupId, group }) =>
      Promise.resolve(
        succeeded({ id: groupId, kind: 'group' as const, ...group }),
      ),
    ),
    deleteGroup: vi.fn(() => Promise.resolve(succeeded(undefined))),
    changeMemberAttributes: vi.fn(({ personId, attributes }) =>
      Promise.resolve(
        succeeded({
          personId,
          name: '',
          email: '',
          roles: [],
          status: 'active' as const,
          groups: [],
          attributes,
        }),
      ),
    ),
    agentProfiles: vi.fn(() => Promise.resolve(succeeded([]))),
    agents: vi.fn(() => Promise.resolve(succeeded([]))),
    agent: vi.fn(() =>
      Promise.resolve(accessFailure(404, 'Agente não encontrado', 'not_found')),
    ),
    createAgent: vi.fn(() =>
      Promise.resolve(accessFailure(500, 'sem resposta pronta')),
    ),
    updateAgent: vi.fn(() =>
      Promise.resolve(accessFailure(500, 'sem resposta pronta')),
    ),
    agentOperators: vi.fn(() =>
      Promise.resolve(succeeded({ enabled: false, revision: 0 })),
    ),
    changeAgentOperators: vi.fn(({ enabled, revision }) =>
      Promise.resolve(succeeded({ enabled, revision: revision + 1 })),
    ),
    ...overrides,
  };
}

export function sessionWith(overrides: Partial<Session> = {}): Session {
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(),
    platformAdmin: false,
    reload: () => undefined,
    agentProfiles: vi.fn(() => Promise.resolve(succeeded([]))),
    agents: vi.fn(() => Promise.resolve(succeeded([]))),
    agent: vi.fn(() =>
      Promise.resolve(accessFailure(404, 'Agente não encontrado', 'not_found')),
    ),
    createAgent: vi.fn(() =>
      Promise.resolve(accessFailure(500, 'sem resposta pronta')),
    ),
    updateAgent: vi.fn(() =>
      Promise.resolve(accessFailure(500, 'sem resposta pronta')),
    ),
    agentOperators: vi.fn(() =>
      Promise.resolve(succeeded({ enabled: false, revision: 0 })),
    ),
    changeAgentOperators: vi.fn(({ enabled, revision }) =>
      Promise.resolve(succeeded({ enabled, revision: revision + 1 })),
    ),
    ...overrides,
  };
}

export interface AdminProvidersProps {
  readonly session?: Session;
  readonly children: ReactNode;
}

export function AdminProviders({
  session = sessionWith(),
  children,
}: Readonly<AdminProvidersProps>) {
  return (
    <SessionProvider value={session}>
      <ToastProvider>
        <SwitchGuardProvider>{children}</SwitchGuardProvider>
      </ToastProvider>
    </SessionProvider>
  );
}
