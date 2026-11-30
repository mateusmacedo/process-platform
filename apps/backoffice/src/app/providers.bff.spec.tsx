import { render, screen } from '@testing-library/react';

import { useSession } from '@/core/session/session-context';

import { AppProviders } from './providers';

vi.mock('@/core/config/app-config', () => ({
  appConfig: { appName: 'Backoffice', sessionSource: 'bff' },
}));

function Probe() {
  const { status, user } = useSession();
  return (
    <p>
      {status} · {user?.displayName ?? 'ninguém'}
    </p>
  );
}

describe('AppProviders com a sessão do BFF', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('entrega aos filhos a sessão de quem está logado no BFF', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn(
        async () =>
          new Response(JSON.stringify({ user: { displayName: 'Ana' } }), {
            status: 200,
          }),
      ),
    );

    render(
      <AppProviders>
        <Probe />
      </AppProviders>,
    );

    expect(screen.getByText('loading · ninguém')).toBeTruthy();
    expect(await screen.findByText('ready · Ana')).toBeTruthy();
  });
});
