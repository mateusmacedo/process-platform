//@ts-check
const { join } = require('node:path');

/**
 * Os cabeçalhos de segurança de toda resposta do painel: telas, estáticos e `public/`.
 *
 * WHY: a política de conteúdo só diz quem pode embutir o painel (ninguém). Restringir scripts pede um código por pedido
 * e tiraria as telas prontas do build. O `X-Frame-Options` repete a regra para navegador sem `frame-ancestors`.
 *
 * NOTE: o `Referrer-Policy` fica na própria origem porque o endereço das telas leva o id de cards e execuções.
 */
const securityHeaders = [
  { key: 'X-Content-Type-Options', value: 'nosniff' },
  { key: 'Referrer-Policy', value: 'same-origin' },
  {
    key: 'Permissions-Policy',
    value: 'camera=(), geolocation=(), microphone=(), payment=(), usb=()',
  },
  { key: 'Content-Security-Policy', value: "frame-ancestors 'none'" },
  { key: 'X-Frame-Options', value: 'DENY' },
];

/**
 * O navegador só volta a este endereço por HTTPS, pelos próximos dois anos.
 *
 * WHY: nunca para o `localhost`. A regra vale para o nome inteiro, em qualquer porta, e fica guardada no navegador:
 * bastaria alguém confiar no certificado local para o login do Floci (`http://localhost:4566`) e todo outro projeto da
 * máquina pararem de abrir. A decisão é por pedido porque a imagem é a mesma em todo ambiente.
 */
const httpsOnly = {
  source: '/:path*',
  missing: [{ type: 'host', value: 'localhost' }],
  headers: [
    {
      key: 'Strict-Transport-Security',
      value: 'max-age=63072000; includeSubDomains',
    },
  ],
};

/**
 * WHY: o build standalone é o artefato de deploy na AWS (Lambda ou container); a raiz do rastreio é a do monorepo
 * para levar as dependências do workspace pnpm junto.
 */
const monorepoRoot = join(__dirname, '../../..');

/**
 * WHY: a partir do 16.4 o dev server responde 403 a /_next/* vindo de origem fora da lista (só localhost por padrão);
 * o ADR 0006 manda declarar o 127.0.0.1, para quem abrir o painel por esse endereço. O e2e local abre o painel do
 * Floci em localhost e não o usa. Vale só em desenvolvimento.
 */
const e2eDevOrigins = ['127.0.0.1'];

/**
 * WHY: Cache Components com Partial Prefetching é o modelo que vira padrão no Next 17. O `partialPrefetching` fica
 * explícito porque, sem valor, o Next registra aviso e o trata como `false`.
 *
 * @type {import('next').NextConfig}
 */
const nextConfig = {
  output: 'standalone',
  outputFileTracingRoot: monorepoRoot,
  allowedDevOrigins: e2eDevOrigins,
  cacheComponents: true,
  partialPrefetching: true,
  sassOptions: {
    quietDeps: true,
  },
  headers: async () => [
    { source: '/:path*', headers: securityHeaders },
    httpsOnly,
  ],
};

module.exports = nextConfig;
