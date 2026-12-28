import { type NextRequest, NextResponse, type ProxyConfig } from 'next/server';

import { signInPageUrl } from '@/core/session/session-routes';

const ACCESS_COOKIE = 'bo_access';
const REFRESH_COOKIE = 'bo_refresh';
const SECURE_COOKIE_PREFIX = '__Host-';

/**
 * WHY: os nomes são contrato com o `backoffice-bff`, que grava os cookies (`cmd/backoffice-bff/cookies.go`), com o
 * prefixo `__Host-` quando seguros. Basta um deles: o access vence antes, e o refresh o renova no BFF.
 */
const SESSION_COOKIES = [
  ACCESS_COOKIE,
  REFRESH_COOKIE,
  `${SECURE_COOKIE_PREFIX}${ACCESS_COOKIE}`,
  `${SECURE_COOKIE_PREFIX}${REFRESH_COOKIE}`,
] as const;

/** NOTE: só a presença; quem valida o token é o BFF, e o painel nunca o lê. */
function hasSessionCookie(request: NextRequest): boolean {
  for (const name of SESSION_COOKIES) {
    const value = request.cookies.get(name)?.value;
    if (value) {
      return true;
    }
  }
  return false;
}

/**
 * Barreira no servidor: quem chega a uma tela do painel sem cookie de sessão vai para a página de entrar, com o
 * caminho de volta. O `SessionGate` continua cobrindo o cookie que existe, mas já venceu.
 */
export function proxy(request: NextRequest): NextResponse {
  if (hasSessionCookie(request)) {
    return NextResponse.next();
  }
  const { pathname, search } = request.nextUrl;
  const signInPath = signInPageUrl(`${pathname}${search}`);
  return NextResponse.redirect(new URL(signInPath, request.url));
}

/**
 * WHY: ficam de fora a página de entrar, a saúde (`/health` e `/health/backoffice`, sem sessão), as rotas do BFF
 * (`/auth`, `/access` e `/panel-api`, que respondem 401 sozinhas), os arquivos internos do Next (`/_next/`, inclusive
 * `static` e `image`) e o `favicon.ico`, o único arquivo de `public/`. O Next só lê o `matcher` como texto literal no
 * build: ele não aceita constante nem montagem.
 */
export const config: ProxyConfig = {
  matcher: [
    '/((?!entrar(?:/|$)|health(?:/backoffice)?$|auth(?:/|$)|access(?:/|$)|panel-api(?:/|$)|_next/|favicon[.]ico$).*)',
  ],
};
