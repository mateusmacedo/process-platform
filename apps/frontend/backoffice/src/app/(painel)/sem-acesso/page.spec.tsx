import { render, screen } from '@testing-library/react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';

import NoAccessPage, { metadata } from './page';

const WORKSPACE = { id: 'w-1', name: 'Jurídico', permissions: ['tasks:read'] };

function renderPage(session: Partial<Session>) {
  const value: Session = {
    status: 'ready',
    user: { displayName: 'Caio' },
    permissions: new Set(),
    reload: () => undefined,
    ...session,
  };
  render(
    <SessionProvider value={value}>
      <NoAccessPage />
    </SessionProvider>,
  );
}

describe('NoAccessPage', () => {
  it('a quem não tem workspace, explica que o usuário ainda não tem acesso e a quem pedir', () => {
    renderPage({ workspaces: [] });

    expect(
      screen.getByRole('heading', { name: 'Seu usuário ainda não tem acesso' }),
    ).toBeTruthy();
    expect(
      screen.getByText(/Peça o acesso a quem administra os usuários\./),
    ).toBeTruthy();
  });

  it('a quem abriu uma área que o workspace ativo não libera, diz qual workspace e as saídas', () => {
    renderPage({
      permissions: new Set(WORKSPACE.permissions),
      workspaces: [WORKSPACE],
      activeWorkspace: WORKSPACE,
    });

    expect(
      screen.getByRole('heading', {
        name: 'Esta área não está liberada para você',
      }),
    ).toBeTruthy();
    expect(
      screen.getByText(
        'Seu acesso em Jurídico não inclui a área que você abriu. Escolha outro espaço de trabalho no menu do usuário ou peça o acesso a quem administra o espaço.',
      ),
    ).toBeTruthy();
  });

  it('sem o workspace ativo na sessão, explica sem o nome dele', () => {
    renderPage({ workspaces: [WORKSPACE] });

    expect(
      screen.getByText(/^Seu acesso não inclui a área que você abriu\./),
    ).toBeTruthy();
  });

  it('define o título da aba', () => {
    expect(metadata.title).toBe('Sem acesso');
  });
});
