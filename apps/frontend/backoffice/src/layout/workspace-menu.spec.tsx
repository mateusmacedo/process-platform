import { fireEvent, render, screen } from '@testing-library/react';

import type { Session, WorkspaceAccess } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';

import { WorkspaceMenu } from './workspace-menu';

const LEGAL: WorkspaceAccess = {
  id: 'w-1',
  name: 'Jurídico',
  permissions: ['boards:read'],
};
const SALES: WorkspaceAccess = {
  id: 'w-2',
  name: 'Vendas',
  permissions: ['tasks:read'],
};

const SWITCH = { name: 'Trocar de espaço' };

function sessionOf(overrides: Partial<Session>): Session {
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(),
    reload: () => undefined,
    ...overrides,
  };
}

function renderMenu(session: Session, onSwitch: () => void = () => undefined) {
  return render(
    <SessionProvider value={session}>
      <WorkspaceMenu onSwitch={onSwitch} />
    </SessionProvider>,
  );
}

describe('WorkspaceMenu', () => {
  it('na sessão sem workspaces, não mostra nada', () => {
    const { container } = renderMenu(sessionOf({}));

    expect(container.innerHTML).toBe('');
  });

  it('enquanto a sessão carrega, não mostra nada', () => {
    const { container } = renderMenu(
      sessionOf({
        status: 'loading',
        workspaces: [LEGAL, SALES],
        activeWorkspace: LEGAL,
      }),
    );

    expect(container.innerHTML).toBe('');
  });

  it('sem nenhum workspace, avisa que não há espaço de trabalho', () => {
    renderMenu(sessionOf({ workspaces: [] }));

    expect(screen.getByText('Nenhum espaço de trabalho')).toBeTruthy();
    expect(screen.queryByRole('button', SWITCH)).toBeNull();
  });

  it('com um workspace, mostra o nome sem a troca', () => {
    renderMenu(
      sessionOf({
        workspaces: [LEGAL],
        activeWorkspace: LEGAL,
        selectWorkspace: vi.fn(),
      }),
    );

    expect(screen.getByText('Espaço de trabalho')).toBeTruthy();
    expect(screen.getByText('Jurídico')).toBeTruthy();
    expect(screen.queryByRole('button', SWITCH)).toBeNull();
  });

  it('na recusa, oferece a troca mesmo a quem tem um espaço só', () => {
    renderMenu(
      sessionOf({
        workspaces: [LEGAL],
        refusedWorkspaceId: 'w-alheio',
        selectWorkspace: vi.fn(),
      }),
    );

    expect(screen.getByText('Nenhum espaço de trabalho')).toBeTruthy();
    expect(screen.getByRole('button', SWITCH)).toBeTruthy();
  });

  it('sem como trocar, mostra só o nome mesmo com dois ou mais', () => {
    renderMenu(
      sessionOf({ workspaces: [LEGAL, SALES], activeWorkspace: LEGAL }),
    );

    expect(screen.getByText('Jurídico')).toBeTruthy();
    expect(screen.queryByRole('button', SWITCH)).toBeNull();
  });

  it('com dois ou mais, mostra o ativo e pede o diálogo ao escolher a troca', () => {
    const onSwitch = vi.fn();
    renderMenu(
      sessionOf({
        workspaces: [LEGAL, SALES],
        activeWorkspace: SALES,
        selectWorkspace: vi.fn(),
      }),
      onSwitch,
    );

    fireEvent.click(screen.getByRole('button', SWITCH));

    expect(screen.getByText('Vendas')).toBeTruthy();
    expect(screen.queryByText('Jurídico')).toBeNull();
    expect(onSwitch).toHaveBeenCalledTimes(1);
  });
});
