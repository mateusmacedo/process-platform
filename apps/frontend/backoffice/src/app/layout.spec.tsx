// @vitest-environment node
import { renderToStaticMarkup } from 'react-dom/server';

import { THEME_STORAGE_KEY } from '@/layout/color-mode';

import RootLayout, { generateMetadata } from './layout';

vi.mock('next/server', () => ({ connection: async () => undefined }));

describe('RootLayout', () => {
  it('renderiza o documento em pt-BR com os filhos dentro do body', () => {
    const html = renderToStaticMarkup(
      <RootLayout>
        <p>Conteúdo da página</p>
      </RootLayout>,
    );

    expect(html).toMatch(/^<html lang="pt-BR"[^>]*>/);
    expect(html).toMatch(
      /<body>[\s\S]*<p>Conteúdo da página<\/p>[\s\S]*<\/body>/,
    );
  });

  it('aplica o tema salvo antes da hidratação, com o script no head', () => {
    const html = renderToStaticMarkup(
      <RootLayout>
        <p>Conteúdo da página</p>
      </RootLayout>,
    );

    expect(html).toMatch(/<head><script>[\s\S]*<\/script><\/head>/);
    expect(html).toContain(THEME_STORAGE_KEY);
  });
});

describe('generateMetadata', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it('usa o nome do painel no título, com o título da página antes dele', async () => {
    vi.stubEnv('APP_NAME', 'Painel do Cliente');

    const metadata = await generateMetadata();

    expect(metadata.title).toEqual({
      default: 'Painel do Cliente',
      template: '%s · Painel do Cliente',
    });
  });

  it('pede aos buscadores que não indexem o painel', async () => {
    const metadata = await generateMetadata();

    expect(metadata.robots).toEqual({ index: false, follow: false });
  });
});
