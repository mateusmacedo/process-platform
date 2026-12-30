import { render, screen } from '@testing-library/react';

import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';

import { PanelLink } from './panel-link';

const SESSION: Session = {
  status: 'ready',
  user: { displayName: 'Ana' },
  permissions: new Set(),
  activeWorkspace: { id: 'w-2', name: 'Vendas', permissions: [] },
  reload: () => undefined,
};

function hrefOf(name: string): string | null {
  return screen.getByRole('link', { name }).getAttribute('href');
}

describe('PanelLink', () => {
  it('leva o espaço em uso no endereço e repassa os atributos do link', () => {
    render(
      <SessionProvider value={SESSION}>
        <PanelLink className="fw-bold" href="/quadro?quadro=b-1">
          Quadro
        </PanelLink>
      </SessionProvider>,
    );

    expect(hrefOf('Quadro')).toBe('/quadro?quadro=b-1&espaco=w-2');
    expect(
      screen
        .getByRole('link', { name: 'Quadro' })
        .classList.contains('fw-bold'),
    ).toBe(true);
  });

  it('sem sessão, mantém o endereço como veio', () => {
    render(<PanelLink href="/processos">Processos</PanelLink>);

    expect(hrefOf('Processos')).toBe('/processos');
  });

  it('sem espaço ativo, mantém o endereço como veio', () => {
    render(
      <SessionProvider value={{ ...SESSION, activeWorkspace: undefined }}>
        <PanelLink href="/processos">Processos</PanelLink>
      </SessionProvider>,
    );

    expect(hrefOf('Processos')).toBe('/processos');
  });
});
