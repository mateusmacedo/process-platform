import { render, screen } from '@testing-library/react';

import { AppStage, panelCredit } from '@/core/config/app-config';
import { FakeAppConfigProvider } from '@/core/config/app-config-fake';

import { AppFooter } from './app-footer';

function renderFooter() {
  render(
    <FakeAppConfigProvider
      config={{ appName: 'Painel do Cliente', appStage: AppStage.Homolog }}
    >
      <AppFooter />
    </FakeAppConfigProvider>,
  );
}

describe('AppFooter', () => {
  it('mostra o nome do painel e o ambiente', () => {
    renderFooter();

    const footer = screen.getByRole('contentinfo');

    expect(footer.textContent).toContain('Painel do Cliente');
    expect(footer.textContent).toContain('ambiente homolog');
  });

  it('credita quem mantém o painel, com o link abrindo em outra aba com segurança', () => {
    renderFooter();

    const link = screen.getByRole('link', { name: panelCredit.name });

    expect(link.getAttribute('href')).toBe(panelCredit.url);
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('rel')).toBe('noopener noreferrer');
  });
});
