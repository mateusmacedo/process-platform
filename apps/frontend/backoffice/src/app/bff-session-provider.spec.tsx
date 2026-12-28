import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import { useSession } from '@/core/session/session-context';
import type { SessionApi } from '@/shared/api/session-api';

import { BffSessionProvider } from './bff-session-provider';

function Probe() {
  const { status, user, signOut, reload } = useSession();
  return (
    <>
      <p>
        {status} · {user?.displayName ?? 'ninguém'}
      </p>
      <button onClick={signOut} type="button">
        Sair
      </button>
      <button onClick={reload} type="button">
        Recarregar
      </button>
    </>
  );
}

const signedInApi: SessionApi = {
  current: async () => ({
    kind: 'signed-in',
    user: { displayName: 'Ana' },
    access: { platformAdmin: false, workspaces: [] },
  }),
  end: async () => undefined,
};

const signedOutApi: SessionApi = {
  current: async () => ({ kind: 'signed-out' }),
  end: async () => undefined,
};

describe('BffSessionProvider', () => {
  afterEach(() => {
    window.history.replaceState({}, '', '/');
    vi.unstubAllGlobals();
  });

  it('entrega aos filhos a sessão lida do BFF', async () => {
    render(
      <BffSessionProvider api={signedInApi} navigate={vi.fn()}>
        <Probe />
      </BffSessionProvider>,
    );

    expect(screen.getByText('loading · ninguém')).toBeTruthy();
    expect(await screen.findByText('ready · Ana')).toBeTruthy();
  });

  it('sem sessão, manda o navegador para a página de entrar com o caminho atual', async () => {
    window.history.replaceState({}, '', '/quadro?card=1');
    const navigate = vi.fn();

    render(
      <BffSessionProvider api={signedOutApi} navigate={navigate}>
        <Probe />
      </BffSessionProvider>,
    );

    await waitFor(() =>
      expect(navigate).toHaveBeenCalledWith(
        '/entrar?returnTo=%2Fquadro%3Fcard%3D1',
      ),
    );
  });

  it('por padrão, navega trocando o endereço do navegador', async () => {
    render(
      <BffSessionProvider api={signedInApi} currentPath={() => '#recarregou'}>
        <Probe />
      </BffSessionProvider>,
    );
    await screen.findByText('ready · Ana');

    fireEvent.click(screen.getByRole('button', { name: 'Recarregar' }));

    await waitFor(() => expect(window.location.hash).toBe('#recarregou'));
  });

  it('por padrão, lê a sessão do BFF pela própria origem', async () => {
    const send = vi.fn(
      async () =>
        new Response(JSON.stringify({ user: { displayName: 'Bia' } }), {
          status: 200,
        }),
    );
    vi.stubGlobal('fetch', send);

    render(
      <BffSessionProvider navigate={vi.fn()}>
        <Probe />
      </BffSessionProvider>,
    );

    expect(await screen.findByText('ready · Bia')).toBeTruthy();
    expect(send).toHaveBeenCalledWith('/auth/session', expect.anything());
  });
});
