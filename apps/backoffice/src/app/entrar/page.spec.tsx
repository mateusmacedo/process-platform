import { render, screen } from '@testing-library/react';

import SignInPage, { metadata } from './page';

vi.mock('@/core/config/app-config', () => ({
  appConfig: { appName: 'Backoffice', sessionSource: 'bff' },
}));

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(window.location.search),
}));

describe('página Entrar', () => {
  it('mostra o cartão de entrar, fora do shell do painel', () => {
    render(<SignInPage />);

    expect(screen.getByRole('link', { name: 'Entrar' })).toBeTruthy();
    expect(screen.queryByRole('navigation')).toBeNull();
  });

  it('tem o título da aba', () => {
    expect(metadata.title).toBe('Entrar');
  });
});
