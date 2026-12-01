import { render, screen } from '@testing-library/react';

import { AppProviders } from '../providers';
import PainelLayout from './layout';

const navigation = vi.hoisted(() => ({ pathname: '/' }));

vi.mock('next/navigation', () => ({
  usePathname: () => navigation.pathname,
  useRouter: () => ({ replace: () => undefined }),
}));

const SIGNED_IN_ADMIN = {
  user: { displayName: 'Ana' },
  platformAdmin: true,
  workspaces: [],
};

describe('PainelLayout', () => {
  beforeEach(() => {
    vi.stubGlobal('matchMedia', () => ({
      matches: false,
      addEventListener: () => undefined,
      removeEventListener: () => undefined,
    }));
    vi.stubGlobal(
      'fetch',
      vi.fn(
        async () =>
          new Response(JSON.stringify(SIGNED_IN_ADMIN), { status: 200 }),
      ),
    );
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('põe a página dentro do shell: menu lateral, cabeçalho, conteúdo e rodapé', async () => {
    render(
      <AppProviders>
        <PainelLayout>
          <p>Página do painel</p>
        </PainelLayout>
      </AppProviders>,
    );

    expect(await screen.findByText('Página do painel')).toBeTruthy();
    expect(
      screen.getByRole('navigation', { name: 'Menu lateral' }),
    ).toBeTruthy();
    expect(
      screen.getByRole('button', {
        name: 'Mostrar ou esconder o menu lateral',
      }),
    ).toBeTruthy();
    expect(screen.getByRole('contentinfo')).toBeTruthy();
    expect(screen.getByRole('main').textContent).toContain('Página do painel');
  });

  it('oferece o atalho para pular ao conteúdo', () => {
    render(
      <AppProviders>
        <PainelLayout>
          <p>Página do painel</p>
        </PainelLayout>
      </AppProviders>,
    );

    const skip = screen.getByRole('link', { name: 'Pular para o conteúdo' });

    expect(skip.getAttribute('href')).toBe('#conteudo');
    expect(screen.getByRole('main').id).toBe('conteudo');
  });
});
