import { renderHook, waitFor } from '@testing-library/react';
import type { ReactNode } from 'react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { succeeded } from '@/shared/api/api-result';

import { useTaskViewer } from './use-task-viewer';
import { WorkspaceDirectoryProvider } from './workspace-directory';

const PERMISSIONS = ['tasks:read', 'tasks:complete'];
const WORKSPACE = { id: 'w-1', name: 'Jurídico', permissions: PERMISSIONS };

const SESSION: Session = {
  status: 'ready',
  user: { displayName: 'Ana', personId: 'p-1' },
  permissions: new Set(PERMISSIONS),
  workspaces: [WORKSPACE],
  activeWorkspace: WORKSPACE,
  reload: () => undefined,
};

const SOURCE = {
  workspaceId: 'w-1',
  reader: {
    workspace: async () =>
      succeeded({ members: [{ personId: 'p-1', name: 'Ana' }] }),
  },
};

interface WrapperProps {
  readonly children: ReactNode;
}

describe('useTaskViewer', () => {
  it('dá a pessoa da sessão, as permissões de tarefa e a lista do espaço quando ela chega', async () => {
    const wrapper = ({ children }: WrapperProps) => (
      <SessionProvider value={SESSION}>
        <WorkspaceDirectoryProvider source={SOURCE}>
          {children}
        </WorkspaceDirectoryProvider>
      </SessionProvider>
    );
    const { result } = renderHook(() => useTaskViewer(), { wrapper });

    expect(result.current.viewer).toEqual({
      personId: 'p-1',
      completes: true,
      assigns: false,
    });
    expect(result.current.directory).toBeNull();
    await waitFor(() =>
      expect(result.current.directory?.people).toEqual([
        { id: 'p-1', name: 'Ana' },
      ]),
    );
  });

  it('sem sessão nem lista do espaço, não oferece ação nenhuma', () => {
    const { result } = renderHook(() => useTaskViewer());

    expect(result.current).toEqual({
      viewer: { personId: undefined, completes: false, assigns: false },
      directory: null,
    });
  });
});
