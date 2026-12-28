// @vitest-environment node
import { createRequire } from 'node:module';

import type { NextConfig } from 'next';

const nextConfig: NextConfig = createRequire(import.meta.url)(
  '../next.config.js',
);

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
