import { render, screen } from '@testing-library/react';

import { SignInCard } from './sign-in-card';

const config = vi.hoisted(() => ({
  appName: 'Backoffice',
  sessionSource: 'bff' as 'bff' | 'fixed',
}));

vi.mock('@/core/config/app-config', () => ({ appConfig: config }));

vi.mock('next/navigation', () => ({
  useSearchParams: () => new URLSearchParams(window.location.search),
}));

function renderAt(address: string) {
  window.history.replaceState({}, '', address);
  render(<SignInCard />);
}

describe('SignInCard', () => {
  afterEach(() => {
    config.sessionSource = 'bff';
    window.history.replaceState({}, '', '/');
  });

  it('oferece o entrar, que leva ao login do provedor pelo BFF', () => {
    renderAt('/entrar');

    expect(screen.getByRole('heading', { name: 'Backoffice' })).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Entrar' })).toHaveProperty(
      'href',
      `${window.location.origin}/auth/login`,
    );
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('leva adiante o caminho para onde a pessoa queria ir', () => {
    renderAt('/entrar?returnTo=%2Fquadro%3Fcard%3D1');

    expect(
      screen.getByRole('link', { name: 'Entrar' }).getAttribute('href'),
    ).toBe('/auth/login?returnTo=%2Fquadro%3Fcard%3D1');
  });

  it('não monta link para outro site', () => {
    renderAt('/entrar?returnTo=%2F%2Fevil.example');

    expect(
      screen.getByRole('link', { name: 'Entrar' }).getAttribute('href'),
    ).toBe('/auth/login');
  });

  it.each([
    [
      'indisponivel',
      'Não foi possível falar com o serviço de login. Tente de novo em instantes.',
    ],
    ['invalido', 'O login não pôde ser concluído. Tente de novo.'],
    ['negado', 'O acesso foi negado pelo provedor de login.'],
    ['qualquer-outro', 'O login não pôde ser concluído. Tente de novo.'],
  ])('explica o motivo %s quando o login falha', (reason, message) => {
    renderAt(`/entrar?erro=${reason}`);

    expect(screen.getByRole('alert').textContent).toBe(message);
  });

  it('sem login no ambiente, avisa e aponta para o painel', () => {
    config.sessionSource = 'fixed';

    renderAt('/entrar');

    expect(screen.getByText('Este ambiente não usa login.')).toBeTruthy();
    expect(
      screen
        .getByRole('link', { name: 'Ir para o painel' })
        .getAttribute('href'),
    ).toBe('/');
    expect(screen.queryByRole('link', { name: 'Entrar' })).toBeNull();
  });
});
