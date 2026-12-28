// @vitest-environment node
import { createRequire } from 'node:module';

import type { NextConfig } from 'next';

const nextConfig: NextConfig = createRequire(import.meta.url)(
  '../next.config.js',
);

function bffRewrites(bffUrl: string | undefined) {
  vi.stubEnv('BFF_URL', bffUrl);
  return nextConfig.rewrites?.();
}

function rewritesTo(bffUrl: string) {
  return [
    { source: '/auth/:path*', destination: `${bffUrl}/auth/:path*` },
    { source: '/access/:path*', destination: `${bffUrl}/access/:path*` },
    {
      source: '/panel-api/:path*',
      destination: `${bffUrl}/panel-api/:path*`,
    },
  ];
}

describe('rewrites do BFF', () => {
  afterEach(() => {
    vi.unstubAllEnvs();
  });

  it.each([undefined, '', '/', '///'])(
    'não repassa nada quando o endereço do BFF é %j',
    async (bffUrl) => {
      await expect(bffRewrites(bffUrl)).resolves.toEqual([]);
    },
  );

  it('repassa as rotas do BFF para o endereço dele', async () => {
    await expect(bffRewrites('http://localhost:8080')).resolves.toEqual(
      rewritesTo('http://localhost:8080'),
    );
  });

  it.each(['http://localhost:8080/', 'http://localhost:8080///'])(
    'tira as barras do fim de %s',
    async (bffUrl) => {
      await expect(bffRewrites(bffUrl)).resolves.toEqual(
        rewritesTo('http://localhost:8080'),
      );
    },
  );

  it('mantém as barras do meio do endereço', async () => {
    await expect(bffRewrites('http://localhost:8080/bff//')).resolves.toEqual(
      rewritesTo('http://localhost:8080/bff'),
    );
  });

  it('lê em tempo linear um endereço com muitas barras seguidas que não estão no fim', async () => {
    const bffUrl = `http://localhost${'/'.repeat(200_000)}bff`;

    await expect(bffRewrites(bffUrl)).resolves.toEqual(rewritesTo(bffUrl));
  });
});

describe('cabeçalhos de segurança', () => {
  it('valem para toda resposta do painel', async () => {
    const [everywhere] = (await nextConfig.headers?.()) ?? [];

    expect(everywhere?.source).toBe('/:path*');
    expect(everywhere?.has).toBeUndefined();
    expect(everywhere?.missing).toBeUndefined();
  });

  it('exigem HTTPS em todo endereço, menos no localhost', async () => {
    const [, httpsOnly] = (await nextConfig.headers?.()) ?? [];

    expect(httpsOnly).toEqual({
      source: '/:path*',
      missing: [{ type: 'host', value: 'localhost' }],
      headers: [
        {
          key: 'Strict-Transport-Security',
          value: 'max-age=63072000; includeSubDomains',
        },
      ],
    });
  });

  it.each([
    ['X-Content-Type-Options', 'nosniff'],
    ['Referrer-Policy', 'same-origin'],
    [
      'Permissions-Policy',
      'camera=(), geolocation=(), microphone=(), payment=(), usb=()',
    ],
    ['Content-Security-Policy', "frame-ancestors 'none'"],
    ['X-Frame-Options', 'DENY'],
  ])('mandam %s', async (key, value) => {
    const rules = await nextConfig.headers?.();

    expect(rules?.[0]?.headers).toContainEqual({ key, value });
  });
});
