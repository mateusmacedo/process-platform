import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import {
  type SwitchGuard,
  SwitchGuardProvider,
  useSwitchGuard,
} from '@/core/session/switch-guards';

import { AppHeader } from './app-header';
import { ShellProvider } from './shell-context';

vi.mock('next/navigation', () => ({
  usePathname: () => '/quadro',
  useRouter: () => ({ push: () => undefined }),
}));

function Draft(guard: Readonly<SwitchGuard>) {
  useSwitchGuard(guard);
  return null;
}

function renderWithDraft(draft: SwitchGuard) {
  const signOut = vi.fn();
  const session: Session = {
    status: 'ready',
    user: { displayName: 'Maria Souza' },
    permissions: new Set(),
    reload: () => undefined,
    signOut,
  };
  render(
    <SwitchGuardProvider>
      <SessionProvider value={session}>
        <ShellProvider>
          <AppHeader />
          <Draft {...draft} />
        </ShellProvider>
      </SessionProvider>
    </SwitchGuardProvider>,
  );
  return signOut;
}

function clickSignOut(): void {
  fireEvent.click(screen.getByRole('button', { name: 'Sair' }));
}

/** Se o navegador perguntaria antes de sair da página. */
function browserWouldAsk(): boolean {
  const event = new Event('beforeunload', { cancelable: true });
  window.dispatchEvent(event);
  return event.defaultPrevented;
}

describe('"Sair" com alteração não salva', () => {
  beforeEach(() => {
    vi.stubGlobal('matchMedia', () => ({
      matches: false,
      addEventListener: () => undefined,
      removeEventListener: () => undefined,
    }));
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('pergunta antes de encerrar a sessão, e cancelar mantém a sessão e o rascunho', async () => {
    const signOut = renderWithDraft({ hasChanges: true });

    clickSignOut();

    expect(signOut).not.toHaveBeenCalled();
    await screen.findByRole('dialog', { name: 'Alterações não salvas' });

    fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
    expect(signOut).not.toHaveBeenCalled();
    expect(browserWouldAsk()).toBe(true);
  });

  it('"Sair sem salvar" encerra a sessão, sem o navegador perguntar de novo', async () => {
    const signOut = renderWithDraft({ hasChanges: true });

    clickSignOut();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Sair sem salvar' }),
    );

    await waitFor(() => expect(signOut).toHaveBeenCalledOnce());
    expect(browserWouldAsk()).toBe(false);
  });

  it('"Salvar e sair" grava antes de encerrar a sessão', async () => {
    let finishSaving: (saved: boolean) => void = () => undefined;
    const save = vi.fn(
      () =>
        new Promise<boolean>((resolve) => {
          finishSaving = resolve;
        }),
    );
    const signOut = renderWithDraft({ hasChanges: true, save });

    clickSignOut();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Salvar e sair' }),
    );

    expect(save).toHaveBeenCalledOnce();
    expect(signOut).not.toHaveBeenCalled();
    finishSaving(true);
    await waitFor(() => expect(signOut).toHaveBeenCalledOnce());
  });

  it('não encerra a sessão quando a gravação falha', async () => {
    const save = vi.fn(async () => false);
    const signOut = renderWithDraft({ hasChanges: true, save });

    clickSignOut();
    fireEvent.click(
      await screen.findByRole('button', { name: 'Salvar e sair' }),
    );

    await screen.findByRole('alert');
    expect(signOut).not.toHaveBeenCalled();
  });

  it('sem alteração pendente, sai sem perguntar', () => {
    const signOut = renderWithDraft({ hasChanges: false });

    clickSignOut();

    expect(signOut).toHaveBeenCalledOnce();
    expect(screen.queryByRole('dialog')).toBeNull();
  });
});
