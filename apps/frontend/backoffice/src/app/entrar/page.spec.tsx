import { render, screen } from '@testing-library/react';

import { FakeAppConfigProvider } from '@/core/config/app-config-fake';

import SignInPage, { metadata } from './page';

vi.mock('@/app/entrar/sign-in-api-default', async () => {
  const { fakeBff } = await import('@/app/entrar/sign-in-test-kit');
  return { defaultSignInApi: fakeBff({}).api };
});

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(window.location.search),
}));

describe('página Entrar', () => {
  it('mostra o cartão de entrar, fora do shell do painel', () => {
    render(
      <FakeAppConfigProvider config={{ appName: 'Painel do Cliente' }}>
        <SignInPage />
      </FakeAppConfigProvider>,
    );

    expect(
      screen.getByRole('heading', { name: 'Painel do Cliente' }),
    ).toBeTruthy();
    expect(screen.queryByRole('navigation')).toBeNull();
  });

  it('tem o título da aba', () => {
    expect(metadata.title).toBe('Entrar');
  });
});
