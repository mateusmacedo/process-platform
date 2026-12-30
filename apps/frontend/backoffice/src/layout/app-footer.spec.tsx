import { render, screen } from '@testing-library/react';

import { AppStage, panelCredit } from '@/core/config/app-config';
import { FakeAppConfigProvider } from '@/core/config/app-config-fake';
import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';

import { AppFooter } from './app-footer';

const SESSION: Session = {
  status: 'ready',
  user: { displayName: 'Ana' },
  permissions: new Set(),
  workspaces: [{ id: 'w-1', name: 'Jurídico', permissions: [] }],
  activeWorkspace: { id: 'w-1', name: 'Jurídico', permissions: [] },
  reload: () => undefined,
};

function renderFooter(session?: Session) {
  const footer = <AppFooter />;
  render(
    <FakeAppConfigProvider
      config={{ appName: 'Painel do Cliente', appStage: AppStage.Homolog }}
    >
      {session ? (
        <SessionProvider value={session}>{footer}</SessionProvider>
      ) : (
        footer
      )}
    </FakeAppConfigProvider>,
  );
}

describe('AppFooter', () => {
  it('mostra o nome do painel e o ambiente', () => {
    renderFooter();

    const footer = screen.getByRole('contentinfo');

    expect(footer.textContent).toContain('Painel do Cliente');
    expect(footer.textContent).toContain('ambiente homolog');
  });

  it('credita quem mantém o painel, com o link abrindo em outra aba com segurança', () => {
    renderFooter();

    const link = screen.getByRole('link', { name: panelCredit.name });

    expect(link.getAttribute('href')).toBe(panelCredit.url);
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toBe('noopener noreferrer');
  });

  it('mostra o nome do espaço em uso sem abrir o menu', () => {
    renderFooter(SESSION);

    expect(screen.getByText('Espaço: Jurídico')).toBeTruthy();
  });

  it('na recusa, diz que nenhum espaço está aberto, sem o nome de nenhum', () => {
    renderFooter({
      ...SESSION,
      activeWorkspace: undefined,
      refusedWorkspaceId: 'w-alheio',
    });

    expect(screen.getByText('Nenhum espaço de trabalho aberto')).toBeTruthy();
    expect(screen.queryByText(/Espaço:/)).toBeNull();
  });

  it.each<[string, Session]>([
    ['enquanto a sessão carrega', { ...SESSION, status: 'loading' }],
    ['sem espaço ativo', { ...SESSION, activeWorkspace: undefined }],
  ])('%s, não mostra espaço', (_, session) => {
    renderFooter(session);

    expect(screen.queryByText(/Espaço:/)).toBeNull();
  });
});
