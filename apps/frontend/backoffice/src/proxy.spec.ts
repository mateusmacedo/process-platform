// @vitest-environment node
import { readdirSync } from 'node:fs';
import { relative } from 'node:path';
import { fileURLToPath } from 'node:url';

import {
  getRedirectUrl,
  unstable_doesMiddlewareMatch,
} from 'next/experimental/testing/server';
import { NextRequest } from 'next/server';

import { config, proxy } from './proxy';

const ORIGIN = 'http://painel.test';

interface PanelRequest {
  readonly path: string;
  readonly cookie?: string;
}

function panelRequest({ path, cookie }: PanelRequest): NextRequest {
  const headers = new Headers();
  if (cookie) {
    headers.set('cookie', cookie);
  }
  return new NextRequest(`${ORIGIN}${path}`, { headers });
}

function matches(path: string): boolean {
  return unstable_doesMiddlewareMatch({ config, url: path });
}

const PUBLIC_FOLDER = fileURLToPath(new URL('../public', import.meta.url));

function publicPaths(): string[] {
  return readdirSync(PUBLIC_FOLDER, { recursive: true, withFileTypes: true })
    .filter((entry) => entry.isFile() && entry.name !== '.gitkeep')
    .map(
      (entry) =>
        `/${relative(PUBLIC_FOLDER, `${entry.parentPath}/${entry.name}`)}`,
    );
}

describe('proxy', () => {
  it.each(['bo_access', 'bo_refresh', '__Host-bo_access', '__Host-bo_refresh'])(
    'deixa passar quem tem o cookie %s',
    (name) => {
      const request = panelRequest({ path: '/quadro', cookie: `${name}=x` });

      const response = proxy(request);

      expect(getRedirectUrl(response)).toBeNull();
    },
  );

  it('leva quem não tem cookie para a página de entrar, com o caminho e a query de volta', () => {
    const request = panelRequest({ path: '/processos/tarefas?card=1' });

    const response = proxy(request);

    expect(response.status).toBe(307);
    expect(getRedirectUrl(response)).toBe(
      `${ORIGIN}/entrar?returnTo=%2Fprocessos%2Ftarefas%3Fcard%3D1`,
    );
  });

  it('leva quem não tem cookie na entrada do painel para a página de entrar, sem caminho de volta', () => {
    const response = proxy(panelRequest({ path: '/' }));

    expect(getRedirectUrl(response)).toBe(`${ORIGIN}/entrar`);
  });

  it('não conta cookie de sessão vazio, nem cookie de outro nome', () => {
    const request = panelRequest({
      path: '/quadro',
      cookie: 'bo_refresh=; bo_id=x; bo_login=x',
    });

    const response = proxy(request);

    expect(getRedirectUrl(response)).toBe(
      `${ORIGIN}/entrar?returnTo=%2Fquadro`,
    );
  });
});

describe('config.matcher', () => {
  it.each([
    '/',
    '/quadro',
    '/processos/execucao?run=1',
    '/administracao/espacos',
    '/sem-acesso',
    '/entrada',
    '/authors',
    '/accessos',
    '/healthy',
    '/health/detalhes',
    '/health/backoffice-bff',
  ])('protege a rota do painel %s', (path) => {
    expect(matches(path)).toBe(true);
  });

  it.each([
    '/entrar',
    '/entrar?returnTo=%2Fquadro',
    '/auth',
    '/auth/session',
    '/auth/logout',
    '/access/me',
    '/panel-api/boards',
    '/_next/static/chunks/main.js',
    '/_next/image?url=%2Fx.png&w=64&q=75',
    '/favicon.ico',
    '/health',
    '/health/backoffice',
  ])('deixa de fora %s', (path) => {
    expect(matches(path)).toBe(false);
  });

  // WHY: a borda entrega `public/` sem sessão. O arquivo novo só entra ali quando a barreira também o deixa de fora.
  it('deixa de fora todo arquivo de public', () => {
    expect(publicPaths()).toContain('/favicon.ico');
    expect(publicPaths().filter(matches)).toEqual([]);
  });
});
