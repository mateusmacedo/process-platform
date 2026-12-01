import { fireEvent, render, screen } from '@testing-library/react';

import type { Session, WorkspaceAccess } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';

import { WorkspaceSwitcher } from './workspace-switcher';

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

function sessionOf(overrides: Partial<Session>): Session {
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(),
    reload: () => undefined,
    ...overrides,
  };
}

function renderSwitcher(session: Session) {
  return render(
    <SessionProvider value={session}>
      <ul>
        <WorkspaceSwitcher />
      </ul>
    </SessionProvider>,
  );
}

describe('WorkspaceSwitcher', () => {
  it('na sessão sem workspaces, não mostra nada', () => {
    const { container } = renderSwitcher(sessionOf({}));

    expect(container.querySelector('li')).toBeNull();
  });

  it('enquanto a sessão carrega, não mostra nada', () => {
    const { container } = renderSwitcher(
      sessionOf({
        status: 'loading',
        workspaces: [LEGAL, SALES],
        activeWorkspace: LEGAL,
      }),
    );

    expect(container.querySelector('li')).toBeNull();
  });

  it('sem nenhum workspace, avisa que não há espaço de trabalho', () => {
    renderSwitcher(sessionOf({ workspaces: [] }));

    expect(screen.getByText('Nenhum espaço de trabalho')).toBeTruthy();
  });

  it('com um workspace, mostra o nome sem menu para abrir', () => {
    const { container } = renderSwitcher(
      sessionOf({
        workspaces: [LEGAL],
        activeWorkspace: LEGAL,
        selectWorkspace: vi.fn(),
      }),
    );

    expect(container.querySelector('li')?.textContent).toBe(
      'Espaço de trabalho: Jurídico',
    );
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('sem como trocar, mostra só o nome mesmo com dois ou mais', () => {
    renderSwitcher(
      sessionOf({ workspaces: [LEGAL, SALES], activeWorkspace: LEGAL }),
    );

    expect(screen.getByText('Jurídico')).toBeTruthy();
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('com dois ou mais, lista os workspaces e marca o ativo', () => {
    renderSwitcher(
      sessionOf({
        workspaces: [LEGAL, SALES],
        activeWorkspace: SALES,
        selectWorkspace: vi.fn(),
      }),
    );

    fireEvent.click(
      screen.getByRole('button', { name: 'Espaço de trabalho: Vendas' }),
    );

    const legal = screen.getByRole('button', { name: 'Jurídico' });
    const sales = screen.getByRole('button', { name: 'Vendas' });
    expect(legal.classList.contains('active')).toBe(false);
    expect(sales.classList.contains('active')).toBe(true);
  });

  it('escolher um workspace troca o ativo pela sessão', () => {
    const selectWorkspace = vi.fn();
    renderSwitcher(
      sessionOf({
        workspaces: [LEGAL, SALES],
        activeWorkspace: LEGAL,
        selectWorkspace,
      }),
    );

    fireEvent.click(
      screen.getByRole('button', { name: 'Espaço de trabalho: Jurídico' }),
    );
    fireEvent.click(screen.getByRole('button', { name: 'Vendas' }));

    expect(selectWorkspace).toHaveBeenCalledWith('w-2');
  });
});
