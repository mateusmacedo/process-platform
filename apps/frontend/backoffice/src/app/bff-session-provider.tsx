'use client';

import type { ReactNode } from 'react';

import { SessionProvider } from '@/core/session/session-context';
import { createSessionApi, type SessionApi } from '@/shared/api/session-api';
import { useBffSession } from '@/shared/hooks/use-bff-session';

const bffSessionApi = createSessionApi();

/**
 * WHY: navegação completa, e não a do roteador do Next, para que o entrar e o sair recarreguem o painel sem nada da
 * sessão anterior na memória e passem pelo `proxy.ts`.
 */
function assignLocation(url: string): void {
  window.location.assign(url);
}

function locationPath(): string {
  return `${window.location.pathname}${window.location.search}`;
}

/** NOTE: `api`, `navigate` e `currentPath` existem para o teste trocar o BFF e o navegador. */
export interface BffSessionProviderProps {
  readonly children: ReactNode;
  readonly api?: SessionApi;
  readonly navigate?: (url: string) => void;
  readonly currentPath?: () => string;
}

export function BffSessionProvider({
  children,
  api = bffSessionApi,
  navigate = assignLocation,
  currentPath = locationPath,
}: Readonly<BffSessionProviderProps>) {
  const session = useBffSession({ api, navigate, currentPath });
  return <SessionProvider value={session}>{children}</SessionProvider>;
}
