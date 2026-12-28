import { act, render, screen } from '@testing-library/react';

import { fakeAppConfig, settledConfig } from '@/core/config/app-config-fake';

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

/**
 * WHY: o layout lê a configuração com `use`, e o `act` síncrono do `render` larga na fila de teste o trabalho que sobra;
 * a sessão chegaria e a tela não mudaria. Fora do `act`, com o agendador do navegador, isso não existe.
 */
async function renderPanel(): Promise<void> {
  await act(async () => {
    render(
      <AppProviders config={settledConfig(fakeAppConfig)}>
        <PainelLayout>
          <p>Página do painel</p>
        </PainelLayout>
      </AppProviders>,
    );
  });
}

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
    await renderPanel();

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

  it('oferece o atalho para pular ao conteúdo', async () => {
    await renderPanel();

    const skip = screen.getByRole('link', { name: 'Pular para o conteúdo' });

    expect(skip.getAttribute('href')).toBe('#conteudo');
    expect(screen.getByRole('main').id).toBe('conteudo');
  });
});
