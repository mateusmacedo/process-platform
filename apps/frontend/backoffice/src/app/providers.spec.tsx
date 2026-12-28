import { fireEvent, render, screen } from '@testing-library/react';

import { fakeAppConfig, settledConfig } from '@/core/config/app-config-fake';
import { useSession } from '@/core/session/session-context';
import { useToast } from '@/shared/ui/toast';

import { AppProviders } from './providers';

function Probe() {
  const { status, user } = useSession();
  const toast = useToast();
  return (
    <>
      <p>
        {status} · {user?.displayName ?? 'ninguém'}
      </p>
      <button onClick={() => toast.info('Provedores ligados.')} type="button">
        Avisar
      </button>
    </>
  );
}

function stubSignedInBff(): void {
  vi.stubGlobal(
    'fetch',
    vi.fn(
      async () =>
        new Response(JSON.stringify({ user: { displayName: 'Ana' } }), {
          status: 200,
        }),
    ),
  );
}

describe('AppProviders', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('entrega aos filhos a sessão de quem está logado no BFF', async () => {
    stubSignedInBff();

    render(
      <AppProviders config={settledConfig(fakeAppConfig)}>
        <Probe />
      </AppProviders>,
    );

    expect(screen.getByText('loading · ninguém')).toBeTruthy();
    expect(await screen.findByText('ready · Ana')).toBeTruthy();
  });

  it('deixa os filhos mostrarem avisos', async () => {
    stubSignedInBff();

    render(
      <AppProviders config={settledConfig(fakeAppConfig)}>
        <Probe />
      </AppProviders>,
    );

    fireEvent.click(screen.getByRole('button', { name: 'Avisar' }));

    expect(await screen.findByText('Provedores ligados.')).toBeTruthy();
  });
});
