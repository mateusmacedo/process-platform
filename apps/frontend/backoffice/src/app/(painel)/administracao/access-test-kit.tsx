import type { ReactNode } from 'react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import type { AccessApi } from '@/shared/api/access-api';
import type {
  WorkspaceDetails,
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
  roles: [
    { id: 'r-reader', name: 'Leitor', permissions: ['boards:read'] },
    {
      id: 'r-admin',
      name: 'Gestor',
      permissions: ['members:manage', 'roles:manage'],
    },
  ],
  members: [
    {
      personId: 'p-ana',
      name: 'Ana',
      email: 'ana@example.com',
      roles: ['r-admin'],
    },
    {
      personId: 'p-bia',
      name: '',
      email: 'bia@example.com',
      roles: ['r-reader'],
    },
  ],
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
): ApiResult<never> {
  return failed({
    kind: status >= 500 ? 'server' : 'invalid',
    status,
    problem: { type: 'forbidden', title: message, status },
  });
}

/** A administração de acesso com respostas prontas; cada teste troca o que precisa. */
export function fakeAccessApi(overrides: Partial<AccessApi> = {}): AccessApi {
  return {
    permissions: vi.fn(() => Promise.resolve(succeeded(PERMISSION_CATALOG))),
    searchPeople: vi.fn(() =>
      Promise.resolve(succeeded({ items: [], nextCursor: null })),
    ),
    workspaces: vi.fn(() =>
      Promise.resolve(succeeded({ items: [LEGAL], nextCursor: null })),
    ),
    createWorkspace: vi.fn((name: string) =>
      Promise.resolve(succeeded({ id: 'w-new', name, permissions: [] })),
    ),
    workspace: vi.fn(() => Promise.resolve(succeeded(LEGAL_DETAILS))),
    createRole: vi.fn(({ role }) =>
      Promise.resolve(succeeded({ id: 'r-new', ...role })),
    ),
    updateRole: vi.fn(({ roleId, role }) =>
      Promise.resolve(succeeded({ id: roleId, ...role })),
    ),
    assignMember: vi.fn(({ personId, roles }) =>
      Promise.resolve(succeeded({ personId, name: '', email: '', roles })),
    ),
    removeMember: vi.fn(() => Promise.resolve(succeeded(undefined))),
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
      <ToastProvider>{children}</ToastProvider>
    </SessionProvider>
  );
}
